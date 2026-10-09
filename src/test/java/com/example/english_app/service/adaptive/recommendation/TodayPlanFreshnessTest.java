package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.TodayPlan;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TodayPlanFreshnessTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 9, 9, 0);

    private final LearnerProfileRepository profiles = mock(LearnerProfileRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private final AdaptiveRecommendationProperties properties = new AdaptiveRecommendationProperties();
    private final TodayPlanFreshness freshness = new TodayPlanFreshness(
            profiles, assignments, mock(RoadmapModuleProgressRepository.class), properties);
    private TodayPlan plan;

    @BeforeEach
    void setUp() {
        plan = TodayPlan.builder().studentId(7L).dirty(false).rulesVersion(properties.getRulesVersion())
                .budgetMinutes(15).profileVersion(3L).generatedAt(NOW.minusMinutes(10))
                .expiresAt(NOW.toLocalDate().plusDays(1).atStartOfDay()).build();
        when(profiles.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder().profileVersion(3L).build()));
        when(assignments.findLatestChangeForStudent(7L)).thenReturn(NOW.minusDays(1));
    }

    @Test
    void recentCleanPlanIsFresh() {
        assertThat(freshness.isFresh(plan, 15, NOW)).isTrue();
    }

    @Test
    void learningEventMarkedThePlanDirty() {
        plan.setDirty(true);
        assertThat(freshness.isFresh(plan, 15, NOW)).isFalse();
    }

    @Test
    void newAssignmentAfterThePlanWasBuilt() {
        when(assignments.findLatestChangeForStudent(7L)).thenReturn(NOW.minusMinutes(1));
        assertThat(freshness.isFresh(plan, 15, NOW)).isFalse();
    }

    @Test
    void oldPlanOtherBudgetOrNewProfileVersion() {
        assertThat(freshness.isFresh(plan, 20, NOW)).isFalse();
        when(profiles.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder().profileVersion(4L).build()));
        assertThat(freshness.isFresh(plan, 15, NOW)).isFalse();
        when(profiles.findById(7L)).thenReturn(Optional.of(LearnerProfile.builder().profileVersion(3L).build()));
        plan.setGeneratedAt(NOW.minusMinutes(31));
        assertThat(freshness.isFresh(plan, 15, NOW)).isFalse();
        assertThat(freshness.isFresh(null, 15, NOW)).isFalse();
    }
}
