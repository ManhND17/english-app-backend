package com.example.english_app.config;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "system-settings")
public class SystemSettingProperties {

    /**
     * How long an instance keeps a setting in memory. Other instances see an admin's change within this time;
     * zero disables caching.
     */
    @NotNull
    private Duration cacheTtl = Duration.ofSeconds(30);
}
