package com.example.english_app.dto.response;

/**
 * Sign-up is waiting for the emailed code: send it to POST /auth/register/verify within {@code expiresInSeconds};
 * a new code can be asked for after {@code resendAfterSeconds}.
 */
public record RegisterOtpResponse(String email, long expiresInSeconds, long resendAfterSeconds) {
}
