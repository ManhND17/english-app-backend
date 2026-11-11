package com.example.english_app.service.systemsetting;

import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.service.assessment.CatSessionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The page shows what the code really uses, so every value here is read from its source, never copied. */
class AlgorithmParametersServiceTest {

    private final AdaptiveLearnerProperties learner = new AdaptiveLearnerProperties();
    private final AdaptiveRecommendationProperties recommendation = new AdaptiveRecommendationProperties();
    private final CatSessionService cat = mock(CatSessionService.class);
    private final AlgorithmParametersService service = new AlgorithmParametersService(learner, recommendation, cat);

    AlgorithmParametersServiceTest() {
        when(cat.maxQuestions(TestPurpose.PLACEMENT)).thenReturn(25);
        when(cat.maxQuestions(TestPurpose.FINAL)).thenReturn(40);
    }

    @Test
    void sm2ReflectsTheReviewSchedule() {
        var sm2 = service.parameters().sm2();

        assertThat(sm2.initialEasiness()).isEqualTo(2.5);
        assertThat(sm2.minEasiness()).isEqualTo(1.3, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(sm2.rememberedQuality()).isEqualTo(3);
        assertThat(sm2.firstIntervalDays()).isEqualTo(1);
        assertThat(sm2.secondIntervalDays()).isEqualTo(6);
        assertThat(sm2.masteredRepetitions()).isEqualTo(3);
        assertThat(sm2.masteredMinQuality()).isEqualTo(4);
        assertThat(sm2.qualityByRating()).containsExactly(
                org.assertj.core.api.Assertions.entry("AGAIN", 0), org.assertj.core.api.Assertions.entry("HARD", 1),
                org.assertj.core.api.Assertions.entry("FAIR", 3), org.assertj.core.api.Assertions.entry("GOOD", 4),
                org.assertj.core.api.Assertions.entry("EASY", 5));
        assertThat(sm2.qualityByCorrectAnswersInRound()).containsExactly(
                org.assertj.core.api.Assertions.entry(0, 0), org.assertj.core.api.Assertions.entry(1, 1),
                org.assertj.core.api.Assertions.entry(2, 3), org.assertj.core.api.Assertions.entry(3, 4),
                org.assertj.core.api.Assertions.entry(4, 5));
    }

    @Test
    void placementReflectsTheAdaptiveTest() {
        var placement = service.parameters().placement();

        assertThat(placement.skillOrder()).containsExactly(Skill.VOCABULARY, Skill.GRAMMAR, Skill.READING,
                Skill.LISTENING, Skill.PRONUNCIATION);
        assertThat(placement.startLevel()).isEqualTo(CefrLevel.A2);
        assertThat(placement.levels()).containsExactly(CefrLevel.values());
        assertThat(placement.placementQuestions()).isEqualTo(25);
        assertThat(placement.finalTestQuestions()).isEqualTo(40);
    }

    @Test
    void learnerFollowsTheConfiguredValues() {
        learner.setAlpha(0.35);
        learner.setSpeakingReliability(0.9);

        var result = service.parameters().learner();

        assertThat(result.alpha()).isEqualTo(0.35);
        assertThat(result.recentScoreWeight()).isEqualTo(0.5);
        assertThat(result.placementConfidence()).isEqualTo(0.3);
        assertThat(result.finalTestConfidence()).isEqualTo(0.8);
        assertThat(result.reliabilityBySource()).containsEntry("SPEAKING", 0.9).containsEntry("VOCABULARY_REVIEW", 0.3)
                .containsEntry("PRONUNCIATION", 0.6).containsEntry("SKILL_EXERCISE", 0.8);
    }

    @Test
    void recommendationExposesTheRulesAndWeights() {
        recommendation.setDefaultBudgetMinutes(20);

        var result = service.parameters().recommendation();

        assertThat(result.rulesVersion()).isEqualTo("2026-10-21.1");
        assertThat(result.defaultBudgetMinutes()).isEqualTo(20);
        assertThat(result.weakPhonemeThreshold()).isEqualTo(60);
        assertThat(result.weights().dueUrgency()).isEqualTo(0.35);
        assertThat(result.weights().weakness()).isEqualTo(0.25);
        assertThat(result.weights().roadmap()).isEqualTo(0.20);
        assertThat(result.weights().goal()).isEqualTo(0.10);
        assertThat(result.weights().freshness()).isEqualTo(0.10);
    }

    @Test
    void jsonShapeIsWhatTheAdminPageReads() throws Exception {
        JsonNode json = new ObjectMapper().valueToTree(service.parameters());

        assertThat(json.fieldNames()).toIterable().containsExactly("sm2", "placement", "learner", "recommendation");
        assertThat(json.at("/sm2/initialEasiness").asDouble()).isEqualTo(2.5);
        assertThat(json.at("/sm2/qualityByRating/EASY").asInt()).isEqualTo(5);
        assertThat(json.at("/sm2/qualityByCorrectAnswersInRound/3").asInt()).isEqualTo(4);
        assertThat(json.at("/placement/skillOrder/0").asText()).isEqualTo("VOCABULARY");
        assertThat(json.at("/placement/startLevel").asText()).isEqualTo("A2");
        assertThat(json.at("/learner/reliabilityBySource/SPEAKING").asDouble()).isEqualTo(1.0);
        assertThat(json.at("/recommendation/weights/dueUrgency").asDouble()).isEqualTo(0.35);
    }
}
