package com.example.english_app.dto.request;

import com.example.english_app.security.oauth2.OAuth2ClientType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OAuth2ExchangeRequest(
        @NotBlank String code,
        @NotNull OAuth2ClientType client) {
}
