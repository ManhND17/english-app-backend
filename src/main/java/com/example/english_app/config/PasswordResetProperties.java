package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Forgot password by email OTP (PasswordResetService): code lifetime, attempt and resend limits. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "auth.password-reset")
public class PasswordResetProperties {

    /** How long the emailed code can be entered. */
    private Duration otpTtl = Duration.ofMinutes(10);

    /** Wrong entries allowed per code; after that the code is dropped and a new one must be requested. */
    private int maxAttempts = 5;

    /** Minimum wait between two codes for the same email. */
    private Duration resendCooldown = Duration.ofSeconds(60);

    /** Codes one email can receive per hour. */
    private int maxSendsPerHour = 5;

    /** How long the token returned by a correct code can be used to set the new password. */
    private Duration resetTokenTtl = Duration.ofMinutes(10);
}
