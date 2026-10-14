package com.example.english_app.entity.enums;

/** Lifecycle of a store subscription, as last reported by the store. */
public enum StoreSubscriptionState {
    /** Payment not completed yet (e.g. cash payment); no entitlement. */
    PENDING,
    ACTIVE,
    /** Renewal payment failed; the user keeps access until the grace period ends. */
    IN_GRACE_PERIOD,
    /** Grace period ended without payment; access is suspended until the payment is fixed. */
    ON_HOLD,
    PAUSED,
    /** Auto-renew turned off; access continues until expiry. */
    CANCELED,
    EXPIRED,
    /** Refunded or revoked; access ends immediately. */
    REVOKED,
    /** Superseded by a newer purchase token after an upgrade, downgrade or resubscribe. */
    REPLACED;

    public boolean grantsAccess() {
        return this == ACTIVE || this == IN_GRACE_PERIOD || this == CANCELED;
    }
}
