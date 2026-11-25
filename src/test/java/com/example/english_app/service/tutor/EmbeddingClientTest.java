package com.example.english_app.service.tutor;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmbeddingClientTest {

    @Test
    void aPerMinuteQuotaWaitsAsLongAsGeminiAsks() {
        String body = """
                {"error": {"code": 429, "details": [{"@type": "type.googleapis.com/google.rpc.RetryInfo",
                  "retryDelay": "34s"}]}}
                """;

        assertThat(EmbeddingClient.waitSeconds(body, 1)).isEqualTo(35);
        assertThat(EmbeddingClient.waitSeconds("{\"retryDelay\": \"12.5s\"}", 1)).isEqualTo(13);
    }

    @Test
    void aDailyQuotaEndsTheRunInsteadOfWaiting() {
        assertThat(EmbeddingClient.waitSeconds("{\"retryDelay\": \"1038s\"}", 1)).isEqualTo(-1);
    }

    @Test
    void withoutADelayTheWaitGrows() {
        assertThat(EmbeddingClient.waitSeconds("{}", 1)).isEqualTo(4);
        assertThat(EmbeddingClient.waitSeconds(null, 3)).isEqualTo(16);
    }
}
