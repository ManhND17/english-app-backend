package com.example.english_app.security.oauth2;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Duration;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.oauth2")
@Validated
public class OAuth2ClientProperties {

    @NotBlank
    private String legacyPostLoginUri;
    @NotBlank
    private String adminPostLoginUri;
    @NotBlank
    private String flutterPostLoginUri;
    @NotNull
    private Duration exchangeCodeTtl = Duration.ofMinutes(2);

    public String postLoginUri(OAuth2ClientType clientType) {
        return switch (clientType) {
            case ADMIN_WEB -> requireConfigured(adminPostLoginUri, "admin-post-login-uri");
            case FLUTTER -> requireConfigured(flutterPostLoginUri, "flutter-post-login-uri");
            case LEGACY -> requireConfigured(legacyPostLoginUri, "legacy-post-login-uri");
        };
    }

    private String requireConfigured(String uri, String propertyName) {
        if (uri == null || uri.isBlank()) {
            throw new IllegalStateException("Missing app.oauth2." + propertyName);
        }
        return uri;
    }
}
