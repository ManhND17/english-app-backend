package com.example.english_app.service.subscription.appstore;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/**
 * The fields of a decoded JWSTransaction that the backend relies on.
 *
 * @param originalTransactionId stays the same across renewals, upgrades and downgrades in one subscription group
 * @param appAccountToken       UUID the app passed when buying, or null
 * @param environment           Production, Sandbox, Xcode or LocalTesting
 * @param raw                   the decoded payload, stored for audits
 */
public record AppStoreTransaction(
        String transactionId,
        String originalTransactionId,
        String bundleId,
        String productId,
        String type,
        String appAccountToken,
        String environment,
        Instant purchaseDate,
        Instant expiresDate,
        Instant revocationDate,
        JsonNode raw) {

    public static final String AUTO_RENEWABLE = "Auto-Renewable Subscription";
    public static final String PRODUCTION = "Production";
    public static final String SANDBOX = "Sandbox";

    public static AppStoreTransaction from(JsonNode json) {
        return new AppStoreTransaction(
                AppStoreJson.text(json, "transactionId"),
                AppStoreJson.text(json, "originalTransactionId"),
                AppStoreJson.text(json, "bundleId"),
                AppStoreJson.text(json, "productId"),
                AppStoreJson.text(json, "type"),
                AppStoreJson.text(json, "appAccountToken"),
                AppStoreJson.text(json, "environment"),
                AppStoreJson.instant(json, "purchaseDate"),
                AppStoreJson.instant(json, "expiresDate"),
                AppStoreJson.instant(json, "revocationDate"),
                json);
    }
}
