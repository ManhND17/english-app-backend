package com.example.english_app.service.subscription.googleplay;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The fields of a Play Developer API {@code SubscriptionPurchaseV2} that the
 * backend relies on.
 *
 * @param subscriptionState    e.g. SUBSCRIPTION_STATE_ACTIVE
 * @param acknowledgementState ACKNOWLEDGEMENT_STATE_PENDING until the purchase
 *                             is acknowledged
 * @param linkedPurchaseToken  token this purchase replaces (upgrade, downgrade,
 *                             resubscribe), or null
 * @param obfuscatedAccountId  value the app passed as obfuscatedAccountId when
 *                             buying, or null
 * @param raw                  the full response, stored for audits
 */
public record GooglePlaySubscription(
        String subscriptionState,
        String acknowledgementState,
        String linkedPurchaseToken,
        String latestOrderId,
        boolean testPurchase,
        String obfuscatedAccountId,
        Instant startTime,
        List<LineItem> lineItems,
        JsonNode raw) {

    public record LineItem(String productId, Instant expiryTime, boolean autoRenewEnabled,
                           boolean signupPromotion, boolean freeTrial) {
        public LineItem(String productId, Instant expiryTime, boolean autoRenewEnabled) {
            this(productId, expiryTime, autoRenewEnabled, false, false);
        }

        public LineItem(String productId, Instant expiryTime, boolean autoRenewEnabled, boolean signupPromotion) {
            this(productId, expiryTime, autoRenewEnabled, signupPromotion, false);
        }
    }

    public static GooglePlaySubscription from(JsonNode json) {
        List<LineItem> items = new ArrayList<>();
        String latestOrderId = null;
        for (JsonNode item : json.path("lineItems")) {
            JsonNode promo = item.path("signupPromotion");
            boolean hasPromo = promo.isObject() && !promo.isEmpty();
            boolean isFreeTrial = item.path("offerPhase").has("freeTrial");
            items.add(new LineItem(
                    text(item, "productId"),
                    instant(item, "expiryTime"),
                    item.path("autoRenewingPlan").path("autoRenewEnabled").asBoolean(false),
                    hasPromo,
                    isFreeTrial));
            if (latestOrderId == null) {
                latestOrderId = text(item, "latestSuccessfulOrderId");
            }
        }
        return new GooglePlaySubscription(
                text(json, "subscriptionState"),
                text(json, "acknowledgementState"),
                text(json, "linkedPurchaseToken"),
                latestOrderId != null ? latestOrderId : text(json, "latestOrderId"),
                json.has("testPurchase"),
                text(json.path("externalAccountIdentifiers"), "obfuscatedExternalAccountId"),
                instant(json, "startTime"),
                List.copyOf(items),
                json);
    }

    public boolean acknowledged() {
        return !"ACKNOWLEDGEMENT_STATE_PENDING".equals(acknowledgementState);
    }

    /**
     * The line item of the bought product; a subscription purchase holds a single
     * product.
     */
    public LineItem lineItem() {
        return lineItems.isEmpty() ? null : lineItems.get(0);
    }

    public boolean hasProduct(String productId) {
        return lineItems.stream().anyMatch(item -> productId.equals(item.productId()));
    }

    /** True when the subscription was redeemed with a Google Play one-time or vanity promo code. */
    public boolean hasSignupPromotion() {
        LineItem item = lineItem();
        return item != null && item.signupPromotion();
    }

    /** True when the current line item is in a free-trial offer phase. */
    public boolean hasFreeTrial() {
        LineItem item = lineItem();
        return item != null && item.freeTrial();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : Instant.parse(value);
    }
}
