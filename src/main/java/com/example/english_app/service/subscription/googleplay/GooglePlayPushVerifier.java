package com.example.english_app.service.subscription.googleplay;

import com.example.english_app.config.GooglePlayProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.google.auth.oauth2.TokenVerifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Checks the OIDC token Cloud Pub/Sub attaches to push requests, so only our push subscription can
 * call the RTDN endpoint.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GooglePlayPushVerifier {

    private static final String BEARER = "Bearer ";

    private final GooglePlayProperties properties;

    public void verify(String authorizationHeader) {
        GooglePlayProperties.PubSub pubsub = properties.getPubsub();
        if (!pubsub.isVerifyToken()) {
            return;
        }
        if (isBlank(pubsub.getAudience()) || isBlank(pubsub.getServiceAccountEmail())) {
            log.error("google-play.pubsub.audience / service-account-email is not configured; rejecting RTDN push");
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        try {
            JsonWebSignature token = TokenVerifier.newBuilder()
                    .setAudience(pubsub.getAudience())
                    .build()
                    .verify(authorizationHeader.substring(BEARER.length()));
            Object email = token.getPayload().get("email");
            Object emailVerified = token.getPayload().get("email_verified");
            if (!pubsub.getServiceAccountEmail().equals(email) || !Boolean.TRUE.equals(emailVerified)) {
                log.warn("RTDN push signed by unexpected account: {}", email);
                throw new AppException(ErrorCode.UNAUTHORIZED);
            }
        } catch (TokenVerifier.VerificationException e) {
            log.warn("RTDN push token rejected: {}", e.getMessage());
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
