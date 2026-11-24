package com.example.english_app.dto.response.adaptive.evaluation;

import java.time.LocalDateTime;
import java.util.List;

/**
 * How the daily plan's recommendations turned out (adaptive v2 §4.6). An item shown before today and never started
 * counts as reward 0.
 */
public record RecommendationMetricsResponse(LocalDateTime from, LocalDateTime to, String algorithmVersion,
                                            double targetCorrect, Outcome overall, List<Outcome> byType,
                                            List<FitBucket> fitCurve) {

    /** {@code type} is null for the overall line; gains are in mastery points. */
    public record Outcome(String type, long shown, Double startedPct, Double completedPct, Double averageReward,
                          Double averageMasteryGain) {
    }

    /**
     * Items whose predicted chance of a right answer was in [fromPct, toPct): if the 85% rule holds, completion and
     * gain peak near {@code targetCorrect}.
     */
    public record FitBucket(int fromPct, int toPct, long shown, Double completedPct, Double averageMasteryGain) {
    }
}
