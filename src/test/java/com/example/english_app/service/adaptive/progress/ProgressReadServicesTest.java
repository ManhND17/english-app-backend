package com.example.english_app.service.adaptive.progress;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.StudyDayResponse;
import com.example.english_app.dto.response.adaptive.StudyTimeResponse;
import com.example.english_app.dto.response.adaptive.UpcomingMilestoneResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.scheduler.ProgressSnapshotReconcileJobAccess;
import com.example.english_app.service.adaptive.activity.StudyTimeService;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.milestone.MilestoneProgressService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProgressReadServicesTest {
    final LearnerProgressSnapshotRepository snapshots = mock(LearnerProgressSnapshotRepository.class);
    final LearnerSkillStateRepository skills = mock(LearnerSkillStateRepository.class);
    final StudentStatRepository stats = mock(StudentStatRepository.class);
    final LearnerProfileService profiles = mock(LearnerProfileService.class);
    final StudyTimeService studyTime = mock(StudyTimeService.class);
    final CurrentRoadmapReader roadmap = mock(CurrentRoadmapReader.class);
    final MilestoneProgressService milestones = mock(MilestoneProgressService.class);
    final ObjectMapper mapper = new ObjectMapper();
    final ProgressSnapshotWriter writer = new ProgressSnapshotWriter(snapshots, null, null, null, null, null, mapper);
    final ProgressSummaryService summary = new ProgressSummaryService(profiles, skills, snapshots, stats, studyTime,
            roadmap, writer, milestones);
    final ProgressHistoryService history = new ProgressHistoryService(snapshots, writer);
    final LocalDate today = LocalDate.now(AppTimeZone.ZONE);

    @BeforeEach void setup() {
        when(profiles.ensureProfile(7L)).thenReturn(LearnerProfile.builder().studentId(7L).cefrLevel(CefrLevel.A2)
                .overallMastery(new BigDecimal("58.40")).build());
        when(studyTime.getStudyTime(7L, 1)).thenReturn(StudyTimeResponse.builder()
                .today(StudyDayResponse.builder().date(today).totalMinutes(24).activityCount(5).build()).build());
        when(roadmap.read(7L)).thenReturn(Optional.of(new CurrentRoadmapReader.Position(2, 3, "SPEAKING:12", 5, 12)));
        when(milestones.next(eq(7L), any(LearnerProfile.class), anyList(),
                nullable(StudentStat.class), any())).thenReturn(Optional.empty());
        when(skills.findByStudentIdOrderBySkillAsc(7L)).thenReturn(List.of(
                skill(LearnerSkill.VOCABULARY, LearnerEvidenceSource.PRACTICE, "71.20"),
                skill(LearnerSkill.SPEAKING, LearnerEvidenceSource.PRACTICE, "40.00"),
                skill(LearnerSkill.PRONUNCIATION, LearnerEvidenceSource.PRACTICE, "49.50"),
                skill(LearnerSkill.READING, LearnerEvidenceSource.PLACEMENT, "20.00")));
    }

    static LearnerSkillState skill(LearnerSkill skill, LearnerEvidenceSource source, String mastery) {
        return LearnerSkillState.builder().skill(skill).source(source).mastery(new BigDecimal(mastery)).build();
    }

    LearnerProgressSnapshot snapshot(LocalDate date, String skillsJson, String overall, int minutes) {
        return LearnerProgressSnapshot.builder().studentId(7L).snapshotDate(date).skills(skillsJson)
                .overallMastery(new BigDecimal(overall)).measuredSeconds(minutes * 60).estimatedSeconds(0)
                .activityCount(2).build();
    }

    @Test void summaryComparesPractisedSkillsWithTheSnapshotOfAWeekAgo() {
        LocalDate weekAgo = today.minusDays(7);
        when(snapshots.findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(7L, weekAgo))
                .thenReturn(Optional.of(snapshot(weekAgo, """
                        {"VOCABULARY":{"mastery":67.0},"PRONUNCIATION":{"mastery":52.0},
                         "SPEAKING":{"mastery":40.2},"READING":{"mastery":10.0}}""", "55", 10)));

        var result = summary.summary(7L);

        assertThat(result.getCefr()).isEqualTo("A2");
        assertThat(result.getCurrentRoadmap().week()).isEqualTo(3);
        assertThat(result.getToday().getTotalMinutes()).isEqualTo(24);
        // Placement-only READING is never a focus skill nor a change.
        assertThat(result.getFocusSkills()).containsExactly("SPEAKING", "PRONUNCIATION");
        assertThat(result.getChanges().comparedWith()).isEqualTo(weekAgo);
        assertThat(result.getChanges().skills()).extracting("skill").containsExactly("VOCABULARY", "PRONUNCIATION");
        assertThat(result.getChanges().skills().getFirst().delta()).isEqualByComparingTo("4.20");
        assertThat(result.getChanges().skills().get(1).delta()).isEqualByComparingTo("-2.50");
        assertThat(result.getNextMilestone()).isNull();
    }

    @Test void newStudentIsComparedWithTheFirstEarlierDayAndNeverWithToday() {
        when(snapshots.findFirstByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                7L, today.minusDays(6), today.minusDays(1))).thenReturn(Optional.empty());

        var result = summary.summary(7L);

        assertThat(result.getChanges().comparedWith()).isNull();
        assertThat(result.getChanges().skills()).isEmpty();
    }

    @Test void missedDayBreaksTheStreakEvenBeforeTheStoredValueIsReset() {
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .currentStreak((short) 9).lastActivityDate(today.minusDays(2)).build()));
        assertThat(summary.summary(7L).getStreak().current()).isZero();

        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .currentStreak((short) 9).lastActivityDate(today.minusDays(1)).build()));
        assertThat(summary.summary(7L).getStreak()).satisfies(streak -> {
            assertThat(streak.current()).isEqualTo(9);
            assertThat(streak.studiedToday()).isFalse();
        });
    }

    @Test void summaryIncludesTheClosestUpcomingMilestoneFromF7() {
        when(milestones.next(eq(7L), any(LearnerProfile.class), anyList(),
                nullable(StudentStat.class), any())).thenReturn(Optional.of(new UpcomingMilestoneResponse(
                "STREAK", "7", new BigDecimal("6"), new BigDecimal("7"), new BigDecimal("85.71"))));

        assertThat(summary.summary(7L).getNextMilestone()).satisfies(next -> {
            assertThat(next.type()).isEqualTo("STREAK");
            assertThat(next.progressPercent()).isEqualByComparingTo("85.71");
        });
    }

    @Test void summaryRequiresPlacement() {
        when(profiles.ensureProfile(7L)).thenThrow(ErrorCode.PLACEMENT_TEST_INCOMPLETE.toException());
        assertThatThrownBy(() -> summary.summary(7L))
                .extracting("errorCode").isEqualTo(ErrorCode.PLACEMENT_TEST_INCOMPLETE);
    }

    @Test void historyHasEveryDayAndCarriesMasteryForward() {
        LocalDate from = today.minusDays(6);
        when(snapshots.findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(7L, from.minusDays(1)))
                .thenReturn(Optional.of(snapshot(from.minusDays(3), "{\"VOCABULARY\":{\"mastery\":60.0}}", "50", 5)));
        when(snapshots.findByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(7L, from, today))
                .thenReturn(List.of(snapshot(from.plusDays(2), "{\"VOCABULARY\":{\"mastery\":65.5}}", "52", 22)));

        var result = history.history(7L, "7d");

        assertThat(result.getDays()).hasSize(7);
        assertThat(result.getDays().getFirst().date()).isEqualTo(from);
        assertThat(result.getDays().getLast().date()).isEqualTo(today);
        var first = result.getDays().getFirst();
        assertThat(first.studied()).isFalse();
        assertThat(first.totalMinutes()).isZero();
        assertThat(first.skills().get("VOCABULARY")).isEqualByComparingTo("60.0");
        var studied = result.getDays().get(2);
        assertThat(studied.studied()).isTrue();
        assertThat(studied.totalMinutes()).isEqualTo(22);
        assertThat(result.getDays().get(3).skills().get("VOCABULARY")).isEqualByComparingTo("65.5");
    }

    @Test void historyBeforeTheFirstSnapshotHasNoMastery() {
        var result = history.history(7L, null);
        assertThat(result.getRange()).isEqualTo("30d");
        assertThat(result.getDays()).hasSize(30);
        assertThat(result.getDays().getFirst().overallMastery()).isNull();
        assertThat(result.getDays().getFirst().skills()).isEmpty();
    }

    @Test void unknownRangeIsRejected() {
        assertThatThrownBy(() -> history.history(7L, "365d"))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test void reconcileWritesOnlyMissingSnapshotsAndKeepsGoingAfterAFailure() {
        ProgressSnapshotWriter failing = mock(ProgressSnapshotWriter.class);
        LocalDate yesterday = today.minusDays(1);
        when(snapshots.findStudentsMissingSnapshot(yesterday)).thenReturn(List.of(1L, 2L));
        when(failing.write(1L, yesterday)).thenThrow(new IllegalStateException("broken"));

        int written = ProgressSnapshotReconcileJobAccess.reconcile(snapshots, failing, yesterday);

        assertThat(written).isEqualTo(1);
        verify(failing).write(2L, yesterday);
        verify(failing, never()).write(eq(3L), any());
    }
}
