package com.example.english_app.service.adaptive.progress;

import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProgressSnapshotWriterTest {
    final LearnerProgressSnapshotRepository snapshots = mock(LearnerProgressSnapshotRepository.class);
    final LearnerProfileRepository profiles = mock(LearnerProfileRepository.class);
    final LearnerSkillStateRepository skills = mock(LearnerSkillStateRepository.class);
    final StudentDailyActivityRepository activities = mock(StudentDailyActivityRepository.class);
    final StudentStatRepository stats = mock(StudentStatRepository.class);
    final CurrentRoadmapReader roadmap = mock(CurrentRoadmapReader.class);
    final ProgressSnapshotWriter writer = new ProgressSnapshotWriter(snapshots, profiles, skills, activities, stats,
            roadmap, new ObjectMapper());
    final LocalDate day = LocalDate.of(2026, 10, 12);

    @BeforeEach void setup() {
        when(snapshots.save(any())).thenAnswer(call -> call.getArgument(0));
        when(profiles.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder().studentId(7L)
                .cefrLevel(CefrLevel.A2).overallMastery(new BigDecimal("58.40")).build()));
        when(skills.findByStudentIdOrderBySkillAsc(7L)).thenReturn(List.of(LearnerSkillState.builder()
                .skill(LearnerSkill.VOCABULARY).source(LearnerEvidenceSource.PRACTICE)
                .mastery(new BigDecimal("71.20")).confidence(new BigDecimal("0.820")).build()));
        when(activities.findByStudentIdAndActivityDate(7L, day)).thenReturn(Optional.of(StudentDailyActivity.builder()
                .measuredSeconds(1080).estimatedSeconds(360).activityCount(5).build()));
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .currentStreak((short) 6).lastActivityDate(day).build()));
        when(roadmap.read(7L)).thenReturn(Optional.of(new CurrentRoadmapReader.Position(2, 3, "SPEAKING:12", 5, 12)));
    }

    @Test void snapshotHoldsTheCurrentStateOfTheDay() {
        LearnerProgressSnapshot snapshot = writer.write(7L, day);

        assertThat(snapshot.getSnapshotDate()).isEqualTo(day);
        assertThat(snapshot.getCefrLevel()).isEqualTo(CefrLevel.A2);
        assertThat(snapshot.getOverallMastery()).isEqualByComparingTo("58.40");
        assertThat(writer.readSkills(snapshot).get("VOCABULARY").mastery()).isEqualByComparingTo("71.20");
        assertThat(writer.readSkills(snapshot).get("VOCABULARY").source()).isEqualTo("PRACTICE");
        assertThat(snapshot.getMeasuredSeconds()).isEqualTo(1080);
        assertThat(snapshot.getEstimatedSeconds()).isEqualTo(360);
        assertThat(snapshot.getActivityCount()).isEqualTo(5);
        assertThat(snapshot.getCurrentStreak()).isEqualTo(6);
        assertThat(snapshot.getRoadmapWeek()).isEqualTo(3);
        assertThat(snapshot.getCompletedModules()).isEqualTo(5);
        assertThat(snapshot.getTotalModules()).isEqualTo(12);
    }

    @Test void existingRowIsOverwrittenNotAccumulated() {
        LearnerProgressSnapshot existing = LearnerProgressSnapshot.builder().id(3L).studentId(7L).snapshotDate(day)
                .measuredSeconds(999).activityCount(99).build();
        when(snapshots.findByStudentIdAndSnapshotDate(7L, day)).thenReturn(Optional.of(existing));

        writer.write(7L, day);
        LearnerProgressSnapshot again = writer.write(7L, day);

        assertThat(again).isSameAs(existing);
        assertThat(again.getMeasuredSeconds()).isEqualTo(1080);
        assertThat(again.getActivityCount()).isEqualTo(5);
    }

    @Test void studentWithoutProfileOrRoadmapStillGetsAPartialSnapshot() {
        when(profiles.findById(7L)).thenReturn(Optional.empty());
        when(roadmap.read(7L)).thenReturn(Optional.empty());

        LearnerProgressSnapshot snapshot = writer.write(7L, day);

        assertThat(snapshot.getOverallMastery()).isNull();
        assertThat(snapshot.getRoadmapVersion()).isNull();
        assertThat(snapshot.getActivityCount()).isEqualTo(5);
    }

    @Test void snapshotRecordsZeroStreakWhenStreakExpired() {
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .currentStreak((short) 10).lastActivityDate(day.minusDays(2)).build()));

        LearnerProgressSnapshot snapshot = writer.write(7L, day);

        assertThat(snapshot.getCurrentStreak()).isEqualTo(0);
    }

    @Test void eventLateAfterMidnightIsWrittenToTheDayItHappened() {
        var consumer = new ProgressSnapshotConsumer(writer);
        LearningEvent event = new LearningEvent();
        event.setStudentId(7L);
        event.setEventType(LearningEventType.VOCAB_REVIEWED);
        event.setOccurredAt(LocalDateTime.of(2026, 10, 12, 23, 59, 30));

        consumer.apply(event);

        verify(snapshots).findByStudentIdAndSnapshotDate(7L, day);
        assertThat(consumer.supports(LearningEventType.ROADMAP_WEEK_COMPLETED)).isTrue();
    }

    @Test void roadmapPositionIsTheFirstUnfinishedModule() {
        var position = CurrentRoadmapReader.position(2, List.of(
                module(1, "VOCABULARY:1", RoadmapModuleStatus.COMPLETED),
                module(2, "IPA:BASIC", RoadmapModuleStatus.IN_PROGRESS),
                module(3, "SPEAKING:12", RoadmapModuleStatus.NOT_STARTED)));
        assertThat(position.week()).isEqualTo(2);
        assertThat(position.moduleKey()).isEqualTo("IPA:BASIC");
        assertThat(position.completedModules()).isEqualTo(1);
        assertThat(position.totalModules()).isEqualTo(3);

        var done = CurrentRoadmapReader.position(2, List.of(module(4, "SPEAKING:12", RoadmapModuleStatus.COMPLETED)));
        assertThat(done.week()).isEqualTo(4);
        assertThat(done.moduleKey()).isNull();
    }

    static RoadmapModuleProgress module(int week, String key, RoadmapModuleStatus status) {
        RoadmapModuleProgress module = new RoadmapModuleProgress();
        module.setWeekNumber(week);
        module.setModuleKey(key);
        module.setStatus(status);
        return module;
    }
}
