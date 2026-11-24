package com.example.english_app.dto.response.adaptive.evaluation;

import com.example.english_app.entity.enums.ReviewRating;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Whether the ratings the review sessions derive mean what they should (adaptive v2 §2.6): how many words rated Hard,
 * Good or Easy were remembered at their next review; and whether FSRS's predicted recall matches reality.
 */
public record ReviewCalibrationResponse(LocalDateTime from, LocalDateTime to, double slowFactor, double fastFactor,
                                        int minReviews, List<Rating> ratings, List<RecallBin> fsrsCalibration) {

    public enum Status {
        OK,
        TOO_LOW,
        TOO_HIGH,
        NOT_ENOUGH_DATA
    }

    /**
     * {@code recalledNextPct}: share remembered at the next review; {@code predictedRecallPct}: what FSRS predicted
     * for that review. Targets are null where the design sets none (Again). {@code suggestion}: the configuration
     * change the design prescribes when the rate is off, else null.
     */
    public record Rating(ReviewRating rating, long reviews, Double recalledNextPct, Double predictedRecallPct,
                         Double averageGapDays, Integer targetLowPct, Integer targetHighPct, Status status,
                         String suggestion) {
    }

    /** Reviews whose predicted recall was in [fromPct, toPct): a calibrated FSRS has rememberedPct ≈ predictedPct. */
    public record RecallBin(int fromPct, int toPct, long reviews, Double predictedPct, Double rememberedPct) {
    }
}
