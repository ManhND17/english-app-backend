package com.example.english_app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "azure.speech")
public record AzureSpeechConfig(

        String subscriptionKey,

        String region,

        int timeoutSeconds,

        Integer longFormTimeoutSeconds) {
    public AzureSpeechConfig {
        if (longFormTimeoutSeconds == null || longFormTimeoutSeconds <= 0) {
            longFormTimeoutSeconds = 60;
        }
    }

    public int effectiveLongFormTimeoutSeconds() {
        return longFormTimeoutSeconds != null && longFormTimeoutSeconds > 0
                ? longFormTimeoutSeconds
                : Math.max(60, timeoutSeconds * 4);
    }

    public String sttEndpoint() {
        return String.format("https://%s.stt.speech.microsoft.com", region);
    }

    public String ttsEndpoint() {
        return String.format("https://%s.tts.speech.microsoft.com/cognitiveservices/v1", region);
    }
}
