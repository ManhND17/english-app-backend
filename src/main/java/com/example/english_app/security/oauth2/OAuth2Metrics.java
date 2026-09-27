package com.example.english_app.security.oauth2;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OAuth2Metrics {

    private final MeterRegistry meterRegistry;

    public void loginSucceeded(OAuth2ClientType clientType) {
        meterRegistry.counter(
                "auth.oauth2.login",
                "client", clientType.name(),
                "outcome", "success").increment();
    }

    public void loginFailed(OAuth2ClientType clientType, String errorCode) {
        meterRegistry.counter(
                "auth.oauth2.login",
                "client", clientType.name(),
                "outcome", "failure",
                "error", errorCode).increment();
    }

    public void ticketIssued(OAuth2ClientType clientType) {
        meterRegistry.counter(
                "auth.oauth2.exchange.ticket",
                "client", clientType.name(),
                "outcome", "issued").increment();
    }

    public void ticketConsumed(OAuth2ClientType clientType) {
        meterRegistry.counter(
                "auth.oauth2.exchange.ticket",
                "client", clientType.name(),
                "outcome", "consumed").increment();
    }

    public void ticketRejected() {
        meterRegistry.counter(
                "auth.oauth2.exchange.ticket",
                "client", "UNKNOWN",
                "outcome", "rejected").increment();
    }
}
