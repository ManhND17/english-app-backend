package com.example.english_app.service.subscription.appstore;

import com.example.english_app.entity.enums.StoreOrderOfferType;
import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The fields of a decoded JWSTransaction that the backend relies on.
 *
 * @param originalTransactionId stays the same across renewals, upgrades and downgrades in one subscription group
 * @param appAccountToken       UUID the app passed when buying, or null
 * @param environment           Production, Sandbox, Xcode or LocalTesting
 * @param price                 actual amount charged in milliunits of {@code currency} (0 for free trial / 100% promo)
 * @param currency              ISO 4217 currency code of {@code price}, e.g. VND
 * @param offerDiscountType     FREE_TRIAL, PAY_AS_YOU_GO, PAY_UP_FRONT, or null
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
        Long price,
        String currency,
        String offerDiscountType,
        JsonNode raw) {

    public static final String AUTO_RENEWABLE = "Auto-Renewable Subscription";
    public static final String PRODUCTION = "Production";
    public static final String SANDBOX = "Sandbox";
    private static final BigDecimal MILLIUNITS = BigDecimal.valueOf(1000);

    public AppStoreTransaction(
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
        this(transactionId, originalTransactionId, bundleId, productId, type, appAccountToken, environment,
                purchaseDate, expiresDate, revocationDate, null, null, null, raw);
    }

    public static AppStoreTransaction from(JsonNode json) {
        JsonNode priceNode = json == null ? null : json.get("price");
        Long price = priceNode != null && priceNode.isNumber() ? priceNode.asLong() : null;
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
                price,
                AppStoreJson.text(json, "currency"),
                AppStoreJson.text(json, "offerDiscountType"),
                json);
    }

    /** Actual VND charged by Apple (0 for free trials / 100% offer codes); falls back when non-VND or absent. */
    public BigDecimal paidAmountInVnd(BigDecimal fallback) {
        if (price != null) {
            if (price <= 0L) {
                return BigDecimal.ZERO;
            }
            if ("VND".equalsIgnoreCase(currency)) {
                return BigDecimal.valueOf(price).divide(MILLIUNITS);
            }
            return fallback;
        }
        if ("FREE_TRIAL".equalsIgnoreCase(offerDiscountType)) {
            return BigDecimal.ZERO;
        }
        return fallback;
    }

    public StoreOrderOfferType offerType(BigDecimal planPrice) {
        if ("FREE_TRIAL".equalsIgnoreCase(offerDiscountType)) {
            return StoreOrderOfferType.FREE_TRIAL;
        }
        if (price != null && price <= 0L) {
            return StoreOrderOfferType.PROMO_CODE;
        }
        if ("PAY_UP_FRONT".equalsIgnoreCase(offerDiscountType)
                || "PAY_AS_YOU_GO".equalsIgnoreCase(offerDiscountType)
                || "ONE_TIME".equalsIgnoreCase(offerDiscountType)) {
            return StoreOrderOfferType.DISCOUNT_OFFER;
        }
        if (price != null && "VND".equalsIgnoreCase(currency) && planPrice != null
                && paidAmountInVnd(planPrice).compareTo(planPrice) < 0) {
            return StoreOrderOfferType.DISCOUNT_OFFER;
        }
        return StoreOrderOfferType.REGULAR;
    }
}
