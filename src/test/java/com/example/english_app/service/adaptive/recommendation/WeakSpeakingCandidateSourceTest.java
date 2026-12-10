package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningGoal;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WeakSpeakingCandidateSourceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 9, 0);

    private final SpeakingScenarioRepository scenarios = mock(SpeakingScenarioRepository.class);
    private final WeakSpeakingCandidateSource source =
            new WeakSpeakingCandidateSource(scenarios, new ObjectMapper(), new AdaptiveRoadmapProperties());

    @Test
    void weakSpeakingGetsAScenarioOutsideTheRoadmap() {
        SpeakingScenario scenario = SpeakingScenario.builder().id(90).titleVi("Gọi món").cefrLevel(CefrLevel.A2)
                .build();
        when(scenarios.findPracticeSuggestions(eq(7L), eq(CefrLevel.A2), eq(Set.of(30, 31)), any()))
                .thenReturn(List.of(scenario));

        List<TodayPlanCandidate> candidates = source.collect(context(40, List.of()));

        assertThat(candidates).singleElement().satisfies(candidate -> {
            assertThat(candidate.type()).isEqualTo(TodayPlanItemType.SPEAKING);
            assertThat(candidate.reasonCode()).isEqualTo(RecommendationReasonCode.WEAK_SKILL);
            assertThat(candidate.target().get("scenarioId").asInt()).isEqualTo(90);
            assertThat(candidate.estimatedMinutes()).isEqualTo(8);
        });
    }

    @Test
    void speakingThatIsNeitherWeakNorAFocusGetsNothing() {
        assertThat(source.collect(context(80, List.of()))).isEmpty();
        verifyNoInteractions(scenarios);
    }

    @Test
    void aSpeakingFocusGetsAScenarioEvenWhenSpeakingIsStrong() {
        when(scenarios.findPracticeSuggestions(any(), any(), any(), any())).thenReturn(List.of(
                SpeakingScenario.builder().id(91).titleVi("Hỏi đường").cefrLevel(CefrLevel.A2).build()));

        assertThat(source.collect(context(80, List.of(LearnerSkill.SPEAKING))))
                .singleElement()
                .satisfies(candidate -> assertThat(candidate.reasonCode())
                        .isEqualTo(RecommendationReasonCode.GOAL_FOCUS));
    }

    private static TodayPlanContext context(int speakingMastery, List<LearnerSkill> focus) {
        LearnerSkillState speaking = LearnerSkillState.builder().skill(LearnerSkill.SPEAKING)
                .mastery(BigDecimal.valueOf(speakingMastery)).cefrLevel(CefrLevel.A2).build();
        RoadmapModule roadmapScenarios = RoadmapModule.builder().type("SPEAKING").moduleKey("SPEAKING:5")
                .contentItemIds(List.of(30L, 31L)).itemCount(2).build();
        RoadmapResponse roadmap = RoadmapResponse.builder().milestones(List.of(
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(roadmapScenarios)).build())).build();
        return new TodayPlanContext(7L, NOW.toLocalDate(), NOW, null,
                new GoalSurveyParser.ParsedGoalSurvey(LearningGoal.GENERAL, List.of(), focus, 15),
                null, List.of(speaking), roadmap, null);
    }
}
