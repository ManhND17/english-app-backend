package com.example.english_app.service.subscription.appstore;

import com.example.english_app.entity.enums.StoreEnvironment;
import com.example.english_app.entity.enums.StoreSubscriptionState;

import java.time.LocalDateTime;

/**
 * What the App Store reports about one subscription, ready to be mirrored.
 *
 * @param autoRenewing  null when unknown (a transaction alone does not say); the stored value is kept
 * @param authoritative true for server notifications, whose status is current; false for a transaction the app
 *                      sends, which may be older than what is already stored
 */
public record AppStoreSubscriptionUpdate(
        AppStoreTransaction transaction,
        StoreSubscriptionState state,
        LocalDateTime expiresAt,
        Boolean autoRenewing,
        StoreEnvironment environment,
        boolean authoritative) {
}
