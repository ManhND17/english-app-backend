package com.example.english_app.dto.response.adaptive.evaluation;

import com.example.english_app.service.adaptive.evaluation.EloEvaluation;
import com.example.english_app.service.adaptive.evaluation.KalmanEvaluation;
import com.example.english_app.service.adaptive.evaluation.Metrics;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Checks of the ability models against real answers (adaptive v2 §3.5): the oldest 80% of the history trains the
 * model, every later answer or score is predicted before it is seen.
 */
public record ModelEvaluationResponse(LocalDateTime from, LocalDateTime to, LocalDateTime generatedAt, Elo elo,
                                      List<Kalman> kalman) {

    public enum Status {
        OK,
        /** Fewer test answers or scores than needed for the numbers to mean anything. */
        NOT_ENOUGH_DATA
    }

    /**
     * Grammar, reading, listening. {@code beatsBaselines}: the configured parameters predict better (lower log-loss)
     * than both the question's and the learner's own rate of right answers.
     */
    public record Elo(Status status, int answers, int testAnswers, int learners, int items,
                      EloEvaluation.Params current, Metrics currentMetrics, Metrics itemMeanBaseline,
                      Metrics studentMeanBaseline, boolean beatsBaselines, EloEvaluation.Params best,
                      Metrics bestMetrics, List<EloGridPoint> grid) {
    }

    public record EloGridPoint(double studentAlpha, double studentBeta, Double logLoss, Double auc) {
    }

    /**
     * One skill (pronunciation or speaking). {@code estimatedMeasurementNoise}: variance of same-day scores, to
     * compare with the configured {@code measurementNoise}.
     */
    public record Kalman(String skill, Status status, int scores, int testScores, int learners,
                         double processNoisePerDay, double measurementNoise, Double estimatedMeasurementNoise,
                         KalmanEvaluation.Errors current, KalmanEvaluation.Errors movingAverageBaseline,
                         KalmanEvaluation.Errors lastScoreBaseline, boolean beatsMovingAverage,
                         double bestProcessNoisePerDay, KalmanEvaluation.Errors best, List<KalmanGridPoint> grid) {
    }

    public record KalmanGridPoint(double processNoisePerDay, Double rmse) {
    }
}
