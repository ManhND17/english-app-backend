package com.example.english_app.service.adaptive.evaluation;

import com.example.english_app.repository.adaptive.ModelEvaluationStore.SkillScore;
import com.example.english_app.service.adaptive.model.Kalman;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Replays each learner's scores of one skill in time order the way {@code SkillMasteryModels.applyScore} does, and
 * scores the mastery estimate held just before each test score (scores from the cutoff on) as a prediction of it.
 * The first score of a learner only starts the estimate.
 */
public final class KalmanEvaluation {

    /** The smoothing factor of the moving average used before v2, kept as the baseline. */
    static final double OLD_EWMA_ALPHA = 0.2;

    private KalmanEvaluation() {
    }

    /** Mean absolute and root mean squared error, in score points (0–100). */
    public record Errors(int scores, Double mae, Double rmse) {
    }

    public static Errors kalman(List<SkillScore> scores, LocalDateTime cutoff, double processNoisePerDay,
                                double measurementNoise, double initialVariance) {
        Map<Long, Kalman.Estimate> estimates = new HashMap<>();
        Map<Long, LocalDateTime> lastAt = new HashMap<>();
        ErrorSum errors = new ErrorSum();
        for (SkillScore score : scores) {
            Kalman.Estimate estimate = estimates.get(score.studentId());
            if (estimate == null) {
                estimates.put(score.studentId(), new Kalman.Estimate(score.score(), initialVariance));
            } else {
                double days = Math.max(0, Duration.between(lastAt.get(score.studentId()), score.at()).toMinutes()
                        / 1440.0);
                Kalman.Estimate predicted = Kalman.predict(estimate, processNoisePerDay, days);
                if (!score.at().isBefore(cutoff)) {
                    errors.add(score.score() - predicted.mean());
                }
                estimates.put(score.studentId(), Kalman.update(predicted, score.score(), measurementNoise));
            }
            lastAt.put(score.studentId(), score.at());
        }
        return errors.build();
    }

    /** Baseline: the moving average of v1 (alpha 0.2). */
    public static Errors movingAverage(List<SkillScore> scores, LocalDateTime cutoff) {
        Map<Long, Double> averages = new HashMap<>();
        ErrorSum errors = new ErrorSum();
        for (SkillScore score : scores) {
            Double average = averages.get(score.studentId());
            if (average == null) {
                averages.put(score.studentId(), score.score());
                continue;
            }
            if (!score.at().isBefore(cutoff)) errors.add(score.score() - average);
            averages.put(score.studentId(), average + OLD_EWMA_ALPHA * (score.score() - average));
        }
        return errors.build();
    }

    /** Baseline: the learner's previous score. */
    public static Errors lastScore(List<SkillScore> scores, LocalDateTime cutoff) {
        Map<Long, Double> last = new HashMap<>();
        ErrorSum errors = new ErrorSum();
        for (SkillScore score : scores) {
            Double previous = last.put(score.studentId(), score.score());
            if (previous != null && !score.at().isBefore(cutoff)) errors.add(score.score() - previous);
        }
        return errors.build();
    }

    /**
     * Measurement noise seen in the data: two scores of the same learner on the same day measure nearly the same
     * mastery, so half the mean squared difference of consecutive same-day scores estimates the score variance.
     */
    public static Double sameDayNoise(List<SkillScore> scores) {
        Map<Long, SkillScore> last = new HashMap<>();
        double sum = 0;
        int pairs = 0;
        for (SkillScore score : scores) {
            SkillScore previous = last.put(score.studentId(), score);
            if (previous != null && previous.at().toLocalDate().equals(score.at().toLocalDate())) {
                double difference = score.score() - previous.score();
                sum += difference * difference / 2;
                pairs++;
            }
        }
        return pairs == 0 ? null : sum / pairs;
    }

    private static final class ErrorSum {

        private double absolute;
        private double squared;
        private int count;

        void add(double error) {
            absolute += Math.abs(error);
            squared += error * error;
            count++;
        }

        Errors build() {
            return count == 0 ? new Errors(0, null, null)
                    : new Errors(count, absolute / count, Math.sqrt(squared / count));
        }
    }
}
