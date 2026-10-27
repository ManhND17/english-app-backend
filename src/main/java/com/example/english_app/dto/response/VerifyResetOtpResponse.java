package com.example.english_app.dto.response;

/**
 * A correct OTP: send {@code resetToken} with the new password to POST /auth/reset-password
 * within {@code expiresInSeconds}.
 */
public record VerifyResetOtpResponse(String resetToken, long expiresInSeconds) {
}
