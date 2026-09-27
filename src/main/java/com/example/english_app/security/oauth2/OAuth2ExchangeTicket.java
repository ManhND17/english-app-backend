package com.example.english_app.security.oauth2;

import java.time.Instant;

public record OAuth2ExchangeTicket(
        Long userId,
        OAuth2ClientType clientType,
        Instant issuedAt) {
}
