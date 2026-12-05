package com.example.english_app.service.subscription.appstore;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

public record AppStoreRenewalInfo(boolean autoRenewing, Instant gracePeriodExpiresDate) {

    public static AppStoreRenewalInfo from(JsonNode json) {
        return new AppStoreRenewalInfo(
                json.path("autoRenewStatus").asInt(1) == 1,
                AppStoreJson.instant(json, "gracePeriodExpiresDate"));
    }
}
