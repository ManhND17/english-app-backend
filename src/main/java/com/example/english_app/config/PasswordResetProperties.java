package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Forgot password (PasswordResetService); the code itself follows {@link OtpProperties}. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "auth.password-reset")
public class PasswordResetProperties {

    /** How long the token returned by a correct code can be used to set the new password. */
    private Duration resetTokenTtl = Duration.ofMinutes(10);
}
