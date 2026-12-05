package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.enums.BillingStore;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;
import com.example.english_app.entity.subscription.StoreSubscription;

import java.time.LocalDateTime;

/** A store subscription read inside its transaction, safe to use after it commits. */
public record StoreSubscriptionSnapshot(
        Long id,
        BillingStore store,
        PlanName plan,
        String productId,
        String storeReference,
        StoreSubscriptionState state,
        LocalDateTime expiresAt,
        boolean autoRenewing,
        StoreEnvironment environment,
        boolean acknowledged) {

    static StoreSubscriptionSnapshot of(StoreSubscription subscription) {
        return new StoreSubscriptionSnapshot(
                subscription.getId(),
                subscription.getStore(),
                subscription.getPlan().getName(),
                subscription.getProductId(),
                subscription.getStoreReference(),
                subscription.getState(),
                subscription.getExpiresAt(),
                Boolean.TRUE.equals(subscription.getAutoRenewing()),
                subscription.getEnvironment(),
                Boolean.TRUE.equals(subscription.getAcknowledged()));
    }

    /** A paid purchase must be acknowledged within 3 days; a PENDING (unpaid) one cannot be acknowledged yet. */
    public boolean needsAcknowledgement() {
        return !acknowledged && state.grantsAccess();
    }

    public StoreSubscriptionResponse toResponse() {
        return StoreSubscriptionResponse.builder()
                .plan(plan)
                .store(store)
                .productId(productId)
                .state(state)
                .entitled(state.grantsAccess() && expiresAt != null && expiresAt.isAfter(LocalDateTime.now()))
                .expiresAt(expiresAt)
                .autoRenewing(autoRenewing)
                .environment(environment)
                .build();
    }
}
