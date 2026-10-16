package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.progress.CurrentRoadmapReader;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MilestoneProgressServiceTest {

    private final LearnerMilestoneRepository milestones = mock(LearnerMilestoneRepository.class);
    private final LearnerProfileService profiles = mock(LearnerProfileService.class);
    private final LearnerSkillStateRepository skills = mock(LearnerSkillStateRepository.class);
    private final StudentStatRepository stats = mock(StudentStatRepository.class);
    private final CurrentRoadmapReader roadmap = mock(CurrentRoadmapReader.class);
    private final RoadmapModuleProgressRepository roadmapModules = mock(RoadmapModuleProgressRepository.class);
    private final MilestoneProgressService service = new MilestoneProgressService(
            milestones, profiles, skills, stats, roadmap, roadmapModules, new ObjectMapper());

    private final LearnerProfile profile = LearnerProfile.builder()
            .studentId(7L).totalActivities(42).build();
    private List<LearnerMilestone> achieved;
    private List<LearnerSkillState> skillStates;
    private StudentStat currentStat;
    private Optional<CurrentRoadmapReader.Position> roadmapPosition;

    @BeforeEach
    void setup() {
        achieved = List.of(
                milestone(1L, MilestoneType.STREAK, "7", "{\"streak\":7}"),
                milestone(2L, MilestoneType.ACTIVITY_COUNT, "10", "{\"threshold\":10}"),
                milestone(3L, MilestoneType.SKILL_MASTERY, "VOCABULARY:60",
                        "{\"skill\":\"VOCABULARY\",\"threshold\":60}"));
        when(profiles.ensureProfile(7L)).thenReturn(profile);
        when(milestones.findByStudentIdOrderByAchievedAtDescIdDesc(7L)).thenReturn(achieved.reversed());
        currentStat = StudentStat.builder()
                .studentId(7L).currentStreak((short) 9)
                .lastActivityDate(LocalDate.now(AppTimeZone.ZONE)).build();
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(currentStat));
        skillStates = List.of(
                skill(LearnerSkill.VOCABULARY, LearnerEvidenceSource.PRACTICE, "71.20"),
                skill(LearnerSkill.READING, LearnerEvidenceSource.PLACEMENT, "95.00"));
        when(skills.findByStudentIdOrderBySkillAsc(7L)).thenReturn(skillStates);
        roadmapPosition = Optional.of(new CurrentRoadmapReader.Position(2, 3, "SPEAKING:12", 4, 8));
        when(roadmap.read(7L)).thenReturn(roadmapPosition);
        when(roadmapModules.findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(7L, 2))
                .thenReturn(List.of(
                        roadmapModule(3, RoadmapModuleStatus.COMPLETED),
                        roadmapModule(3, RoadmapModuleStatus.IN_PROGRESS),
                        roadmapModule(4, RoadmapModuleStatus.NOT_STARTED)));
    }

    @Test
    void returnsAchievedAndOneUsefulUpcomingEntryPerCategory() {
        var result = service.milestones(7L);

        assertThat(result.achieved()).extracting("type", "key")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("SKILL_MASTERY", "VOCABULARY:60"),
                        org.assertj.core.groups.Tuple.tuple("ACTIVITY_COUNT", "10"),
                        org.assertj.core.groups.Tuple.tuple("STREAK", "7"));
        assertThat(result.achieved().getFirst().payload()).containsEntry("skill", "VOCABULARY");
        assertThat(result.upcoming()).extracting("type", "key")
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("STREAK", "14"),
                        org.assertj.core.groups.Tuple.tuple("ACTIVITY_COUNT", "50"),
                        org.assertj.core.groups.Tuple.tuple("SKILL_MASTERY", "VOCABULARY:80"),
                        org.assertj.core.groups.Tuple.tuple("ROADMAP_WEEK", "2:3"));
        assertThat(result.upcoming()).extracting("progressPercent")
                .containsExactly(
                        new BigDecimal("64.29"), new BigDecimal("84.00"),
                        new BigDecimal("89.00"), new BigDecimal("50.00"));
        verify(milestones).findByStudentIdOrderByAchievedAtDescIdDesc(7L);
    }

    @Test
    void nextSelectsHighestProgressAndIgnoresPlacementOnlySkills() {
        assertThat(service.next(7L, profile, skillStates, currentStat, roadmapPosition)).get().satisfies(next -> {
            assertThat(next.type()).isEqualTo("SKILL_MASTERY");
            assertThat(next.key()).isEqualTo("VOCABULARY:80");
            assertThat(next.progressPercent()).isEqualByComparingTo("89.00");
        });
    }

    @Test
    void upcomingTieUsesUiOrderAndIsIndependentFromNotificationPriority() {
        LearnerProfile tieProfile = LearnerProfile.builder().studentId(7L).totalActivities(25).build();
        StudentStat tieStat = StudentStat.builder().studentId(7L).currentStreak((short) 7)
                .lastActivityDate(LocalDate.now(AppTimeZone.ZONE)).build();

        assertThat(service.next(7L, tieProfile, List.of(), tieStat, roadmapPosition)).get()
                .extracting("type").isEqualTo("STREAK");
    }

    @Test
    void staleStoredStreakIsShownAsZero() {
        when(stats.findByStudentId(7L)).thenReturn(Optional.of(StudentStat.builder()
                .studentId(7L).currentStreak((short) 20)
                .lastActivityDate(LocalDate.now(AppTimeZone.ZONE).minusDays(2)).build()));

        assertThat(service.milestones(7L).upcoming().getFirst().current()).isEqualByComparingTo("0");
    }

    private LearnerMilestone milestone(Long id, MilestoneType type, String key, String payload) {
        return LearnerMilestone.builder().id(id).studentId(7L).milestoneType(type).milestoneKey(key)
                .achievedAt(LocalDateTime.of(2026, 10, 10, 8, id.intValue())).payload(payload).build();
    }

    private LearnerSkillState skill(LearnerSkill skill, LearnerEvidenceSource source, String mastery) {
        return LearnerSkillState.builder().studentId(7L).skill(skill).source(source)
                .mastery(new BigDecimal(mastery)).build();
    }

    private RoadmapModuleProgress roadmapModule(int week, RoadmapModuleStatus status) {
        return RoadmapModuleProgress.builder().studentId(7L).roadmapVersion(2).weekNumber(week)
                .moduleIndex(1).moduleKey("module-" + week + "-" + status)
                .moduleType("VOCABULARY").doneCount(status == RoadmapModuleStatus.COMPLETED ? 1 : 0)
                .totalCount(1).status(status).build();
    }
}
