package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.enums.RecommendationPriority;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssignmentCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 9, 9, 0);

    private final AssignmentRepository repository = mock(AssignmentRepository.class);
    private final AdaptiveRecommendationProperties properties = new AdaptiveRecommendationProperties();
    private final com.example.english_app.service.subscription.PlanAccessService planAccess = mock(com.example.english_app.service.subscription.PlanAccessService.class);
    private final AssignmentCandidateSource source =
            new AssignmentCandidateSource(repository, properties, new ObjectMapper(), planAccess);

    @org.junit.jupiter.api.BeforeEach
    void basicPlan() {
        when(planAccess.attendablePlans(7L)).thenReturn(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC));
    }

    @Test
    void overdueAssignmentsAreCappedAndDueSoonOnesAreAlwaysIncluded() {
        when(repository.findNotSubmittedOverdue(eq(7L), eq(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC)), eq(NOW), argThat(page -> page.getPageSize() == 2)))
                .thenReturn(List.of(assignment(1L, NOW.minusDays(1)), assignment(2L, NOW.minusDays(5))));
        when(repository.findNotSubmittedDueBetween(eq(7L), eq(java.util.List.of(com.example.english_app.entity.enums.PlanName.BASIC)), eq(NOW), eq(NOW.plusDays(3)), any(Pageable.class)))
                .thenReturn(List.of(assignment(3L, NOW.plusHours(3)), assignment(4L, NOW.plusDays(2))));

        List<TodayPlanCandidate> candidates = source.collect(context());

        assertThat(candidates).extracting(TodayPlanCandidate::priority)
                .containsExactly(RecommendationPriority.P0, RecommendationPriority.P0, RecommendationPriority.P1, null);
    }

    @Test
    void overdueCanBeTurnedOff() {
        properties.setMaxOverdueAssignments(0);
        when(repository.findNotSubmittedDueBetween(any(), any(), any(), any(), any())).thenReturn(List.of());

        source.collect(context());

        verify(repository, never()).findNotSubmittedOverdue(any(), any(), any(), any());
    }

    private Assignment assignment(Long id, LocalDateTime deadline) {
        return Assignment.builder().id(id).title("Bài " + id).moduleType(ModuleType.VOCABULARY)
                .course(Course.builder().id(10L).build()).deadlineAt(deadline).build();
    }

    private TodayPlanContext context() {
        return new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), List.of(), 15),
                null, List.of(), null, null);
    }
}
