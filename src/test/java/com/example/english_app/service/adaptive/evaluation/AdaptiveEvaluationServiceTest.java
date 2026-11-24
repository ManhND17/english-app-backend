package com.example.english_app.service.adaptive.evaluation;

import com.example.english_app.config.AdaptiveEloProperties;
import com.example.english_app.config.AdaptiveKalmanProperties;
import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.dto.request.adaptive.AhpRequest;
import com.example.english_app.dto.response.adaptive.evaluation.AhpResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ReviewCalibrationResponse;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.repository.adaptive.ModelEvaluationStore;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.EloAnswer;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.RatingOutcome;
import com.example.english_app.repository.adaptive.ModelEvaluationStore.SkillScore;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The evaluators on synthetic learners whose true ability is known. */
class AdaptiveEvaluationServiceTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 9, 1, 8, 0);

    private final ModelEvaluationStore store = mock(ModelEvaluationStore.class);
    private final AdaptiveEvaluationService service = new AdaptiveEvaluationService(store,
            new AdaptiveEloProperties(), new AdaptiveKalmanProperties(), new AdaptiveReviewProperties(),
            new AdaptiveRecommendationProperties());

    @Test
    void metricsScorePerfectAndChancePredictions() {
        Metrics.Builder perfect = new Metrics.Builder();
        perfect.add(0.9, true);
        perfect.add(0.8, true);
        perfect.add(0.2, false);
        Metrics m = perfect.build();
        assertThat(m.auc()).isEqualTo(1.0);
        assertThat(m.accuracy()).isEqualTo(1.0);

        Metrics.Builder chance = new Metrics.Builder();
        chance.add(0.5, true);
        chance.add(0.5, false);
        assertThat(chance.build().auc()).isEqualTo(0.5);
        assertThat(chance.build().logLoss()).isCloseTo(Math.log(2), within(1e-9));
    }

    @Test
    void eloPredictsBetterThanEitherRateWhenLearnersAndQuestionsDiffer() {
        List<EloAnswer> answers = raschAnswers(new Random(7));

        ModelEvaluationResponse.Elo elo = service.elo(answers);

        assertThat(elo.status()).isEqualTo(ModelEvaluationResponse.Status.OK);
        assertThat(elo.testAnswers()).isEqualTo(answers.size() - (int) Math.floor(answers.size() * 0.8));
        assertThat(elo.currentMetrics().auc()).isGreaterThan(0.65);
        assertThat(elo.beatsBaselines()).isTrue();
        assertThat(elo.grid()).hasSize(AdaptiveEvaluationService.STUDENT_ALPHAS.size()
                * AdaptiveEvaluationService.STUDENT_BETAS.size());
        assertThat(elo.bestMetrics().logLoss()).isLessThanOrEqualTo(elo.currentMetrics().logLoss());
    }

    @Test
    void kalmanReportsTheSameDayNoiseAndBeatsTheLastScore() {
        Random random = new Random(11);
        List<SkillScore> scores = new ArrayList<>();
        for (long student = 1; student <= 40; student++) {
            double mastery = 40 + random.nextDouble() * 40;
            for (int day = 0; day < 15; day++) {
                for (int repeat = 0; repeat < 2; repeat++) {
                    scores.add(new SkillScore(student, "PRONUNCIATION", mastery + random.nextGaussian() * 10,
                            T0.plusDays(day).plusMinutes(repeat * 5L + student)));
                }
            }
        }
        scores.sort(Comparator.comparing(SkillScore::at));

        ModelEvaluationResponse.Kalman kalman = service.kalman("PRONUNCIATION", scores);

        assertThat(kalman.status()).isEqualTo(ModelEvaluationResponse.Status.OK);
        assertThat(kalman.estimatedMeasurementNoise()).isBetween(70.0, 130.0);
        assertThat(kalman.current().rmse()).isLessThan(kalman.lastScoreBaseline().rmse());
        assertThat(kalman.lastScoreBaseline().rmse()).isCloseTo(10 * Math.sqrt(2), within(2.0));
        assertThat(kalman.grid()).hasSize(AdaptiveEvaluationService.PROCESS_NOISES.size());
    }

    @Test
    void tooFewAnswersAreFlaggedNotHidden() {
        when(store.eloAnswers(any(), any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());
        when(store.skillScores(any(), any(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(List.of());

        ModelEvaluationResponse response = service.modelEvaluation(null, null);

        assertThat(response.elo().status()).isEqualTo(ModelEvaluationResponse.Status.NOT_ENOUGH_DATA);
        assertThat(response.elo().beatsBaselines()).isFalse();
        assertThat(response.kalman()).extracting(ModelEvaluationResponse.Kalman::status)
                .containsOnly(ModelEvaluationResponse.Status.NOT_ENOUGH_DATA);
    }

    @Test
    void hardWordsRememberedTooOftenSuggestALooserSlowThreshold() {
        ReviewCalibrationResponse.Rating hard = service.rating(ReviewRating.HARD,
                new RatingOutcome("HARD", 40, 38, 0.88, 4.2));
        assertThat(hard.recalledNextPct()).isEqualTo(95.0);
        assertThat(hard.status()).isEqualTo(ReviewCalibrationResponse.Status.TOO_HIGH);
        assertThat(hard.suggestion()).contains("2.0 → 2.5");
        assertThat(hard.predictedRecallPct()).isEqualTo(88.0);

        ReviewCalibrationResponse.Rating easy = service.rating(ReviewRating.EASY,
                new RatingOutcome("EASY", 50, 40, 0.9, 20.0));
        assertThat(easy.status()).isEqualTo(ReviewCalibrationResponse.Status.TOO_LOW);
        assertThat(easy.suggestion()).contains("0.7 → 0.6");

        ReviewCalibrationResponse.Rating good = service.rating(ReviewRating.GOOD,
                new RatingOutcome("GOOD", 10, 9, 0.9, 8.0));
        assertThat(good.status()).isEqualTo(ReviewCalibrationResponse.Status.NOT_ENOUGH_DATA);
        assertThat(good.suggestion()).isNull();

        assertThat(service.rating(ReviewRating.AGAIN, null).reviews()).isZero();
    }

    @Test
    void ahpTurnsConsistentTeacherJudgementsIntoPriorityWeights() {
        List<List<Double>> teacher = List.of(
                List.of(1.0, 3.0, 3.0, 5.0),
                List.of(1 / 3.0, 1.0, 1.0, 2.0),
                List.of(1 / 3.0, 1.0, 1.0, 2.0),
                List.of(1 / 5.0, 1 / 2.0, 1 / 2.0, 1.0));

        AhpResponse result = service.ahp(new AhpRequest(List.of(teacher, teacher)));

        assertThat(result.consistent()).isTrue();
        assertThat(result.consistencyRatio()).isLessThan(0.1);
        assertThat(result.weights().values().stream().mapToDouble(Double::doubleValue).sum()).isCloseTo(1, within(1e-3));
        assertThat(result.weights().get("NEED")).isGreaterThan(result.weights().get("GOAL"));
        assertThat(result.priorityWeights().get("goal")).isEqualTo(result.priorityWeights().get("roadmap"));
        assertThat(result.priorityWeights().get("goal")).isCloseTo(
                result.weights().get("GOAL") / result.weights().get("NEED"), within(1e-3));
        assertThat(result.configuration()).containsKey("ADAPTIVE_RECOMMENDATION_PRIORITY_DEADLINE");
    }

    @Test
    void ahpRejectsInconsistentOrMalformedJudgements() {
        List<List<Double>> contradictory = List.of(
                List.of(1.0, 9.0, 1 / 9.0, 1.0),
                List.of(1 / 9.0, 1.0, 9.0, 1.0),
                List.of(9.0, 1 / 9.0, 1.0, 1.0),
                List.of(1.0, 1.0, 1.0, 1.0));
        AhpResponse result = service.ahp(new AhpRequest(List.of(contradictory)));
        assertThat(result.consistent()).isFalse();
        assertThat(result.configuration()).isEmpty();

        List<List<Double>> notReciprocal = List.of(
                List.of(1.0, 3.0, 1.0, 1.0),
                List.of(3.0, 1.0, 1.0, 1.0),
                List.of(1.0, 1.0, 1.0, 1.0),
                List.of(1.0, 1.0, 1.0, 1.0));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.ahp(new AhpRequest(List.of(notReciprocal))))
                .isInstanceOf(com.example.english_app.exception.AppException.class);
    }

    @Test
    void rewardHalvesBetweenCompletionAndMasteryGain() {
        assertThat(com.example.english_app.service.adaptive.recommendation.RecommendationLogAccess.reward(
                true, new java.math.BigDecimal("50"), new java.math.BigDecimal("55"))).isEqualTo(0.75);
        assertThat(com.example.english_app.service.adaptive.recommendation.RecommendationLogAccess.reward(
                true, new java.math.BigDecimal("50"), new java.math.BigDecimal("48"))).isEqualTo(0.5);
        assertThat(com.example.english_app.service.adaptive.recommendation.RecommendationLogAccess.reward(
                true, new java.math.BigDecimal("40"), new java.math.BigDecimal("70"))).isEqualTo(1.0);
    }

    /** Rasch answers: P(right) from the gap between a learner's and a question's true ability, in Elo points. */
    private static List<EloAnswer> raschAnswers(Random random) {
        int learners = 60;
        int items = 40;
        double[] ability = new double[learners];
        double[] difficulty = new double[items];
        for (int i = 0; i < learners; i++) ability[i] = 1100 + random.nextGaussian() * 200;
        for (int j = 0; j < items; j++) difficulty[j] = 1100 + random.nextGaussian() * 200;
        List<EloAnswer> answers = new ArrayList<>();
        for (int round = 0; round < 30; round++) {
            for (int i = 0; i < learners; i++) {
                int j = random.nextInt(items);
                double p = 1 / (1 + Math.pow(10, (difficulty[j] - ability[i]) / 400));
                answers.add(new EloAnswer(i, j, "READING", null, 2, 2, random.nextDouble() < p,
                        T0.plusHours(round).plusSeconds(i)));
            }
        }
        return answers;
    }
}
