package com.example.english_app.service.adaptive.recommendation;

import java.math.BigDecimal;

/** Test access to the package-private reward formula. */
public final class RecommendationLogAccess {

    private RecommendationLogAccess() {
    }

    public static double reward(boolean completed, BigDecimal before, BigDecimal after) {
        return RecommendationLog.reward(completed, before, after);
    }
}
