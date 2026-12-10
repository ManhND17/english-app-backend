package com.example.english_app.service.systemsetting;

import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveKalmanProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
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
    private final AdaptiveEloProperties elo = new AdaptiveEloProperties();
    private final AlgorithmParametersService service = new AlgorithmParametersService(learner, recommendation,
            new AdaptiveFsrsProperties(), new AdaptiveReviewProperties(), elo, new AdaptiveKalmanProperties(),
            new AdaptiveAssessmentProperties(), cat);

    AlgorithmParametersServiceTest() {
        when(cat.maxQuestions(TestPurpose.PLACEMENT)).thenReturn(25);
        when(cat.maxQuestions(TestPurpose.FINAL)).thenReturn(40);
    }

    @Test
    void fsrsReflectsTheMemoryModel() {
        var fsrs = service.parameters().fsrs();

        assertThat(fsrs.desiredRetention()).isEqualTo(0.9);
        assertThat(fsrs.weights()).hasSize(19);
        assertThat(fsrs.gradeByRating()).containsExactly(
                org.assertj.core.api.Assertions.entry("AGAIN", 1), org.assertj.core.api.Assertions.entry("HARD", 2),
                org.assertj.core.api.Assertions.entry("FAIR", 3), org.assertj.core.api.Assertions.entry("GOOD", 3),
                org.assertj.core.api.Assertions.entry("EASY", 4));
        assertThat(service.parameters().vocabularyReview().masteredStabilityDays()).isEqualTo(21);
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
        assertThat(placement.model()).isEqualTo("BAYES_1PL_V1");
        assertThat(placement.gridPoints()).isEqualTo(221);
        assertThat(placement.irtSkills()).doesNotContain(Skill.PRONUNCIATION);
    }

    @Test
    void learnerFollowsTheConfiguredValues() {
        elo.setStudentAlpha(150);

        var result = service.parameters().learner();

        assertThat(result.eloStudentAlpha()).isEqualTo(150);
        assertThat(result.eloCefrAnchors()).containsExactly(800.0, 950.0, 1100.0, 1250.0, 1400.0, 1550.0);
        assertThat(result.kalmanInitialVariance()).isEqualTo(400);
        assertThat(result.placementConfidence()).isEqualTo(0.3);
        assertThat(result.finalTestConfidence()).isEqualTo(0.8);
    }

    @Test
    void recommendationExposesTheRulesAndWeights() {
        recommendation.setDefaultBudgetMinutes(20);

        var result = service.parameters().recommendation();

        assertThat(result.rulesVersion()).isEqualTo("2026-12-07.1");
        assertThat(result.defaultBudgetMinutes()).isEqualTo(20);
        assertThat(result.weakPhonemeThreshold()).isEqualTo(60);
        assertThat(result.algorithmVersion()).isEqualTo("v2");
        assertThat(result.targetCorrect()).isEqualTo(0.85);
        assertThat(result.fitWidth()).isEqualTo(0.15);
        assertThat(result.priorityWeights().goal()).isEqualTo(1.0);
        assertThat(result.priorityWeights().deadline()).isEqualTo(1.0);
        assertThat(result.effect()).containsEntry("VOCABULARY_REVIEW", 1.0);
    }

    @Test
    void jsonShapeIsWhatTheAdminPageReads() throws Exception {
        JsonNode json = new ObjectMapper().valueToTree(service.parameters());

        assertThat(json.fieldNames()).toIterable()
                .containsExactly("fsrs", "vocabularyReview", "placement", "learner", "recommendation");
        assertThat(json.at("/fsrs/desiredRetention").asDouble()).isEqualTo(0.9);
        assertThat(json.at("/fsrs/gradeByRating/EASY").asInt()).isEqualTo(4);
        assertThat(json.at("/vocabularyReview/proficientStabilityDays").asInt()).isEqualTo(90);
        assertThat(json.at("/placement/skillOrder/0").asText()).isEqualTo("VOCABULARY");
        assertThat(json.at("/placement/startLevel").asText()).isEqualTo("A2");
        assertThat(json.at("/learner/kalmanSpeakingNoise").asDouble()).isEqualTo(144);
        assertThat(json.at("/recommendation/priorityWeights/roadmap").asDouble()).isEqualTo(1.0);
    }
}
