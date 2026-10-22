package com.example.english_app.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class AzureSpeechConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class);

    @Configuration
    @EnableConfigurationProperties(AzureSpeechConfig.class)
    static class TestConfig {
    }

    @Test
    void bindsConfigurationPropertiesWithSingleCanonicalConstructor() {
        runner.withPropertyValues(
                "azure.speech.subscription-key=dummy-key",
                "azure.speech.region=japaneast",
                "azure.speech.timeout-seconds=10",
                "azure.speech.long-form-timeout-seconds=90"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AzureSpeechConfig config = context.getBean(AzureSpeechConfig.class);
            assertThat(config.subscriptionKey()).isEqualTo("dummy-key");
            assertThat(config.region()).isEqualTo("japaneast");
            assertThat(config.timeoutSeconds()).isEqualTo(10);
            assertThat(config.longFormTimeoutSeconds()).isEqualTo(90);
            assertThat(config.effectiveLongFormTimeoutSeconds()).isEqualTo(90);
        });
    }

    @Test
    void appliesDefaultLongFormTimeoutWhenMissing() {
        runner.withPropertyValues(
                "azure.speech.subscription-key=dummy-key",
                "azure.speech.region=japaneast",
                "azure.speech.timeout-seconds=10"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AzureSpeechConfig config = context.getBean(AzureSpeechConfig.class);
            assertThat(config.longFormTimeoutSeconds()).isEqualTo(60);
            assertThat(config.effectiveLongFormTimeoutSeconds()).isEqualTo(60);
        });
    }
}
