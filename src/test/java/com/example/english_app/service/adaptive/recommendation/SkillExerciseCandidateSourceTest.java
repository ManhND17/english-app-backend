package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.repository.adaptive.KnowledgeStateRepository;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillExerciseCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 21, 9, 0);

    private final SkillExerciseRepository repository = mock(SkillExerciseRepository.class);
    private final SkillExerciseCandidateSource source = new SkillExerciseCandidateSource(repository, new ObjectMapper(),
            mock(KnowledgeStateRepository.class), new AdaptiveEloProperties());

    @Test
    void strongSkillOutsideTheGoalsStaysACandidateWithASmallGap() {
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.READING), eq(CefrLevel.B1), any(), anyCollection(),
                any())).thenReturn(List.of(exercise(12L, PracticeSkill.READING, CefrLevel.B1, null)));
        LearnerSkillState reading = state(LearnerSkill.READING, 75, CefrLevel.B1);
        reading.setConfidence(new BigDecimal("0.800"));

        List<TodayPlanCandidate> candidates = source.collect(context(List.of(reading), List.of(), null));

        // No Elo answers on the component yet: its gap is the skill's, 0.8 x 0.25 + 0.2 x 0.5 (population).
        assertThat(candidates).singleElement().satisfies(candidate -> {
            assertThat(candidate.reasonCode()).isEqualTo(RecommendationReasonCode.SKILL_REFRESH);
            assertThat(candidate.features().goal()).isFalse();
            assertThat(candidate.features().need()).isCloseTo(0.3, org.assertj.core.api.Assertions.within(1e-9));
            assertThat(candidate.features().predictedCorrect()).isCloseTo(0.5,
                    org.assertj.core.api.Assertions.within(1e-9));
        });
    }

    @Test
    void weakSkillGetsAnExerciseAtItsLevel() {
        SkillExercise exercise = exercise(12L, PracticeSkill.READING, CefrLevel.A2, null);
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.READING), eq(CefrLevel.A2),
                eq(NOW.minusDays(7)), anyCollection(), any())).thenReturn(List.of(exercise));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.READING, 45, CefrLevel.A2)), List.of(), null));

        assertThat(candidates).hasSize(1);
        TodayPlanCandidate candidate = candidates.get(0);
        assertThat(candidate.type()).isEqualTo(TodayPlanItemType.SKILL_EXERCISE);
        assertThat(candidate.skill()).isEqualTo(LearnerSkill.READING);
        assertThat(candidate.reasonCode()).isEqualTo(RecommendationReasonCode.WEAK_SKILL);
        assertThat(candidate.target().path("exerciseId").asLong()).isEqualTo(12L);
        assertThat(candidate.navigation().path("route").asText()).isEqualTo("SKILL_EXERCISE");
        assertThat(candidate.estimatedMinutes()).isEqualTo(6);
        assertThat(candidate.priority()).isNull();
    }

    @Test
    void goalSkillIsSuggestedEvenWhenStrong() {
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.GRAMMAR), eq(CefrLevel.B1), any(), anyCollection(),
                any())).thenReturn(List.of(exercise(30L, PracticeSkill.GRAMMAR, CefrLevel.B1, null)));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.GRAMMAR, 85, CefrLevel.B1)), List.of(LearnerSkill.GRAMMAR), null));

        assertThat(candidates).singleElement()
                .satisfies(candidate -> {
                    assertThat(candidate.reasonCode()).isEqualTo(RecommendationReasonCode.GOAL_FOCUS);
                    assertThat(candidate.features().goal()).isTrue();
                });
    }

    @Test
    void goalSkillWithoutExercisesLeftStepsOneLevelUp() {
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.GRAMMAR), eq(CefrLevel.B1), any(), anyCollection(),
                any())).thenReturn(List.of());
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.GRAMMAR), eq(CefrLevel.B2), any(), anyCollection(),
                any())).thenReturn(List.of(exercise(50L, PracticeSkill.GRAMMAR, CefrLevel.B2, null)));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.GRAMMAR, 85, CefrLevel.B1)), List.of(LearnerSkill.GRAMMAR), null));

        assertThat(candidates).extracting(candidate -> candidate.target().path("exerciseId").asLong())
                .containsExactly(50L);
        verify(repository, never()).findSuggestions(any(), any(), eq(CefrLevel.A2), any(), anyCollection(), any());
    }

    @Test
    void goalSkillAtTheHighestLevelHasNowhereToStepUp() {
        when(repository.findSuggestions(any(), any(), any(), any(), anyCollection(), any())).thenReturn(List.of());

        assertThat(source.collect(context(
                List.of(state(LearnerSkill.READING, 90, CefrLevel.C1)), List.of(LearnerSkill.READING), null)))
                .isEmpty();
        verify(repository).findSuggestions(any(), any(), eq(CefrLevel.C1), any(), anyCollection(), any());
        verify(repository, never()).findSuggestions(any(), any(), eq(CefrLevel.C2), any(), anyCollection(), any());
    }

    @Test
    void weakSkillWithoutExercisesLeftStepsOneLevelDown() {
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.LISTENING), eq(CefrLevel.B1), any(), anyCollection(),
                any())).thenReturn(List.of());
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.LISTENING), eq(CefrLevel.A2), any(), anyCollection(),
                any())).thenReturn(List.of(exercise(40L, PracticeSkill.LISTENING, CefrLevel.A2, null)));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.LISTENING, 30, CefrLevel.B1)), List.of(), null));

        assertThat(candidates).extracting(candidate -> candidate.target().path("exerciseId").asLong())
                .containsExactly(40L);
    }

    @Test
    void nothingLeftAtAnyLevelGivesNoCandidate() {
        when(repository.findSuggestions(any(), any(), any(), any(), anyCollection(), any())).thenReturn(List.of());

        assertThat(source.collect(context(
                List.of(state(LearnerSkill.READING, 30, CefrLevel.A1)), List.of(), null))).isEmpty();
    }

    @Test
    void topicsOfTheCurrentRoadmapWeekArePreferred() {
        RoadmapProgressResponse roadmap = RoadmapProgressResponse.builder()
                .currentWeek(2)
                .milestones(List.of(
                        RoadmapMilestone.builder().weekNumber(1)
                                .modules(List.of(RoadmapModule.builder().topicId((short) 1).build())).build(),
                        RoadmapMilestone.builder().weekNumber(2)
                                .modules(List.of(RoadmapModule.builder().topicId((short) 5).build())).build()))
                .build();
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.READING), eq(CefrLevel.A2), any(),
                eq(Set.of((short) 5)), any())).thenReturn(List.of(exercise(12L, PracticeSkill.READING, CefrLevel.A2,
                (short) 5)));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.READING, 45, CefrLevel.A2)), List.of(), roadmap));

        assertThat(candidates).singleElement()
                .satisfies(candidate -> assertThat(candidate.features().roadmap()).isTrue());
    }

    @Test
    void skipsExercisesAlreadyPresentInCurrentRoadmapWeek() {
        RoadmapProgressResponse roadmap = RoadmapProgressResponse.builder()
                .currentWeek(1)
                .milestones(List.of(RoadmapMilestone.builder()
                        .weekNumber(1)
                        .modules(List.of(RoadmapModule.builder()
                                .type("READING")
                                .moduleKey("READING:W1")
                                .topicId((short) 5)
                                .contentItemIds(List.of(12L))
                                .build()))
                        .build()))
                .build();
        when(repository.findSuggestions(eq(7L), eq(PracticeSkill.READING), eq(CefrLevel.A2), any(),
                eq(Set.of((short) 5)), any())).thenReturn(List.of(
                        exercise(12L, PracticeSkill.READING, CefrLevel.A2, (short) 5),
                        exercise(15L, PracticeSkill.READING, CefrLevel.A2, (short) 5)));

        List<TodayPlanCandidate> candidates = source.collect(context(
                List.of(state(LearnerSkill.READING, 45, CefrLevel.A2)), List.of(), roadmap));

        assertThat(candidates).singleElement()
                .satisfies(candidate -> assertThat(candidate.target().path("exerciseId").asLong()).isEqualTo(15L));
    }

    @Test
    void withoutARoadmapTheTopicListStillMatchesNothing() {
        when(repository.findSuggestions(any(), any(), any(), any(), anyCollection(), any())).thenReturn(List.of());

        source.collect(context(List.of(state(LearnerSkill.READING, 45, CefrLevel.A2)), List.of(), null));

        verify(repository).findSuggestions(eq(7L), eq(PracticeSkill.READING), eq(CefrLevel.A2), any(),
                org.mockito.ArgumentMatchers.argThat((Collection<Short> ids) -> !ids.isEmpty()), any());
    }

    private TodayPlanContext context(List<LearnerSkillState> states, List<LearnerSkill> focusSkills,
            RoadmapProgressResponse roadmap) {
        return new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), focusSkills, 15),
                null, states, null, roadmap);
    }

    private static LearnerSkillState state(LearnerSkill skill, int mastery, CefrLevel cefr) {
        return LearnerSkillState.builder().studentId(7L).skill(skill).cefrLevel(cefr)
                .mastery(new BigDecimal(mastery)).build();
    }

    private static SkillExercise exercise(long id, PracticeSkill skill, CefrLevel cefr, Short topicId) {
        return SkillExercise.builder().id(id).skill(skill).cefrLevel(cefr).title("Exercise " + id)
                .estimatedMinutes((short) 6)
                .topic(topicId == null ? null : Topic.builder().id(topicId).build())
                .build();
    }
}
