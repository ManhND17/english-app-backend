package com.example.english_app.entity.enums;

/** Subscription tiers, lowest first: a plan includes everything of the plans declared before it. */
public enum PlanName {
    BASIC,
    PREMIUM,
    PRO_MAX;

    /** Whether a holder of this plan may use something that requires {@code required}. */
    public boolean covers(PlanName required) {
        return ordinal() >= required.ordinal();
    }
}
