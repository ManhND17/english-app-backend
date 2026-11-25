package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpHeaders;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmbeddingClientTest {

    private static final HttpHeaders NONE = headers(Map.of());

    @Test
    void azureRateLimitsWaitAsLongAsTheHeaderSays() {
        assertThat(EmbeddingClient.waitSeconds(headers(Map.of("retry-after", List.of("20"))), "", 1)).isEqualTo(21);
        assertThat(EmbeddingClient.waitSeconds(headers(Map.of("retry-after-ms", List.of("1500"))), "", 1)).isEqualTo(3);
    }

    @Test
    void aGeminiPerMinuteQuotaWaitsAsLongAsTheBodySays() {
        String body = """
                {"error": {"code": 429, "details": [{"@type": "type.googleapis.com/google.rpc.RetryInfo",
                  "retryDelay": "34s"}]}}
                """;

        assertThat(EmbeddingClient.waitSeconds(NONE, body, 1)).isEqualTo(35);
        assertThat(EmbeddingClient.waitSeconds(NONE, "{\"retryDelay\": \"12.5s\"}", 1)).isEqualTo(13);
    }

    @Test
    void aDailyQuotaEndsTheRunInsteadOfWaiting() {
        assertThat(EmbeddingClient.waitSeconds(NONE, "{\"retryDelay\": \"1038s\"}", 1)).isEqualTo(-1);
        assertThat(EmbeddingClient.waitSeconds(headers(Map.of("retry-after", List.of("86400"))), "", 1)).isEqualTo(-1);
    }

    @Test
    void withoutADelayTheWaitGrows() {
        assertThat(EmbeddingClient.waitSeconds(NONE, "{}", 1)).isEqualTo(4);
        assertThat(EmbeddingClient.waitSeconds(null, null, 3)).isEqualTo(16);
    }

    @Test
    void openAiVectorsAreReturnedInTheOrderOfTheTexts() {
        TutorProperties properties = new TutorProperties();
        properties.setEmbeddingDimensions(2);
        EmbeddingClient client = new EmbeddingClient(properties, new ObjectMapper());
        String body = """
                {"data": [{"index": 1, "embedding": [0.3, 0.4]}, {"index": 0, "embedding": [0.1, 0.2]}]}
                """;

        List<float[]> vectors = client.openAiVectors(body, 2);

        assertThat(vectors.get(0)).containsExactly(0.1f, 0.2f);
        assertThat(vectors.get(1)).containsExactly(0.3f, 0.4f);
    }

    @Test
    void vectorsOfTheWrongSizeAreRejected() {
        TutorProperties properties = new TutorProperties();
        EmbeddingClient client = new EmbeddingClient(properties, new ObjectMapper());

        assertThatThrownBy(() -> client.openAiVectors("{\"data\": [{\"index\": 0, \"embedding\": [0.1]}]}", 1))
                .isInstanceOf(TutorAiException.class);
    }

    private static HttpHeaders headers(Map<String, List<String>> values) {
        return HttpHeaders.of(values, (name, value) -> true);
    }
}
