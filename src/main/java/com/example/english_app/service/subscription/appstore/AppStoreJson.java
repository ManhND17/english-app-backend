package com.example.english_app.service.subscription.appstore;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;

/** App Store payloads carry dates as epoch milliseconds. */
final class AppStoreJson {

    private AppStoreJson() {
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    static Instant instant(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.canConvertToLong() ? Instant.ofEpochMilli(value.asLong()) : null;
    }
}
