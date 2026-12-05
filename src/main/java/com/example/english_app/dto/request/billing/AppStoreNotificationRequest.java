package com.example.english_app.dto.request.billing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AppStoreNotificationRequest(String signedPayload) {
}
