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
    private String postLoginUri;
    @NotNull
    private Duration exchangeCodeTtl = Duration.ofMinutes(2);
}
