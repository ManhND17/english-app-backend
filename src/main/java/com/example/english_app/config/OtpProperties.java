package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Emailed 6-digit codes (OtpService), shared by sign-up and forgot password: lifetime, attempt and resend limits. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "auth.otp")
public class OtpProperties {

    /** How long a code can be entered; for sign-up also how long the pending account details are kept. */
    private Duration ttl = Duration.ofMinutes(10);

    /** Wrong entries allowed per code; after that the code (and a pending sign-up) is dropped. */
    private int maxAttempts = 5;

    /** Minimum wait between two codes for the same email and purpose. */
    private Duration resendCooldown = Duration.ofSeconds(60);

    /** Codes one email can receive per hour for one purpose. */
    private int maxSendsPerHour = 5;
}
