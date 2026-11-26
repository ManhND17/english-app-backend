package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.config.TutorProperties.Provider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Embeddings of chunks and questions, from an OpenAI-compatible API (Azure OpenAI) or Gemini, at
 * tutor.embedding-dimensions so both fit the same kb_chunk column.
 */
@Slf4j
@Component
public class EmbeddingClient {

    static final int MAX_BATCH = 100;
    private static final int MAX_TRIES = 6;
    private static final int QUERY_TRIES = 2;
    private static final long MAX_WAIT_SECONDS = 65;
    private static final Duration DOCUMENT_TIMEOUT = Duration.ofSeconds(60);
    // "retryDelay": "34s" in the RetryInfo detail of a Gemini 429 answer.
    private static final Pattern RETRY_DELAY = Pattern.compile("\"retryDelay\"\\s*:\\s*\"(\\d+)(?:\\.\\d+)?s\"");

    private final TutorProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public EmbeddingClient(TutorProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public List<float[]> embedDocuments(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        int batch = Math.min(MAX_BATCH, properties.getEmbeddingBatchSize());
        for (int from = 0; from < texts.size(); from += batch) {
            vectors.addAll(embed(texts.subList(from, Math.min(texts.size(), from + batch)), false, MAX_TRIES));
        }
        return vectors;
    }

    public float[] embedQuery(String text) {
        // Someone is waiting for the answer: one quick retry, then the answer goes on without sources.
        return embed(List.of(text), true, QUERY_TRIES).getFirst();
    }

    private List<float[]> embed(List<String> texts, boolean query, int maxTries) {
        boolean openAi = properties.getEmbeddingProvider() == Provider.OPENAI;
        Duration timeout = query ? properties.getQueryEmbeddingTimeout() : DOCUMENT_TIMEOUT;
        HttpRequest request = openAi ? openAiRequest(texts, timeout) : geminiRequest(texts, query, timeout);
        for (int attempt = 1; ; attempt++) {
            HttpResponse<String> response = send(request);
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return openAi ? openAiVectors(response.body(), texts.size()) : geminiVectors(response.body(), texts.size());
            }
            boolean retryable = response.statusCode() == 429 || response.statusCode() >= 500;
            String error = response.body() == null ? "" : response.body();
            long wait = maxTries == QUERY_TRIES ? 1 : waitSeconds(response.headers(), error, attempt);
            if (!retryable || attempt >= maxTries || wait < 0) {
                throw new TutorAiException(properties.getEmbeddingProvider() + " embedding returned HTTP "
                        + response.statusCode() + ": " + error.substring(0, Math.min(300, error.length())));
            }
            log.info("{} embedding answered HTTP {}; retrying in {}s (attempt {}/{})", properties.getEmbeddingProvider(),
                    response.statusCode(), wait, attempt, maxTries);
            pause(wait);
        }
    }

    private HttpRequest openAiRequest(List<String> texts, Duration timeout) {
        TutorProperties.OpenAi openAi = properties.getOpenai();
        requireKey(openAi.getApiKey());
        Map<String, Object> body = Map.of(
                "model", openAi.getEmbeddingModel(),
                "input", texts,
                "dimensions", properties.getEmbeddingDimensions());
        return HttpRequest.newBuilder(URI.create(openAi.getBaseUrl() + "/embeddings"))
                .timeout(timeout)
                .header("Authorization", "Bearer " + openAi.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
    }

    /** Chunks and questions use different task types, as the Gemini model expects. */
    private HttpRequest geminiRequest(List<String> texts, boolean query, Duration timeout) {
        TutorProperties.Gemini gemini = properties.getGemini();
        requireKey(gemini.getApiKey());
        String model = "models/" + gemini.getEmbeddingModel();
        List<Map<String, Object>> requests = texts.stream()
                .map(text -> Map.<String, Object>of(
                        "model", model,
                        "content", Map.of("parts", List.of(Map.of("text", text))),
                        "taskType", query ? "RETRIEVAL_QUERY" : "RETRIEVAL_DOCUMENT",
                        "outputDimensionality", properties.getEmbeddingDimensions()))
                .toList();
        return HttpRequest.newBuilder(URI.create(gemini.getApiBaseUrl() + "/" + model + ":batchEmbedContents"))
                .timeout(timeout)
                .header("x-goog-api-key", gemini.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(Map.of("requests", requests))))
                .build();
    }

    private void requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new TutorAiException("No API key configured for " + properties.getEmbeddingProvider() + " embeddings");
        }
    }

    private String json(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new TutorAiException("Cannot encode embedding request", e);
        }
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new TutorAiException("Embedding request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Embedding interrupted", e);
        }
    }

    /** {@code {"data": [{"index": 0, "embedding": [...]}, ...]}}; the order of data is not guaranteed. */
    List<float[]> openAiVectors(String body, int expected) {
        JsonNode data = read(body).path("data");
        if (data.size() != expected) {
            throw new TutorAiException("Embedding API returned " + data.size() + " vectors for " + expected);
        }
        float[][] vectors = new float[expected][];
        for (JsonNode item : data) {
            int index = item.path("index").asInt(-1);
            if (index < 0 || index >= expected) {
                throw new TutorAiException("Embedding API returned index " + index);
            }
            vectors[index] = vector(item.path("embedding"));
        }
        return Arrays.asList(vectors);
    }

    List<float[]> geminiVectors(String body, int expected) {
        JsonNode embeddings = read(body).path("embeddings");
        if (embeddings.size() != expected) {
            throw new TutorAiException("Gemini returned " + embeddings.size() + " embeddings for " + expected);
        }
        List<float[]> vectors = new ArrayList<>(expected);
        for (JsonNode embedding : embeddings) {
            vectors.add(vector(embedding.path("values")));
        }
        return vectors;
    }

    private float[] vector(JsonNode values) {
        if (values.size() != properties.getEmbeddingDimensions()) {
            throw new TutorAiException("Embedding has " + values.size() + " dimensions");
        }
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) values.get(i).asDouble();
        }
        return vector;
    }

    private JsonNode read(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (IOException e) {
            throw new TutorAiException("Cannot read embedding response", e);
        }
    }

    /**
     * Seconds to wait before trying again: what the API asks for (Azure: Retry-After or retry-after-ms header;
     * Gemini: retryDelay in the body), otherwise a growing backoff. A delay over a minute means a daily quota: -1, so
     * the run ends at once and the next hourly run continues from there.
     */
    static long waitSeconds(HttpHeaders headers, String errorBody, int attempt) {
        Long asked = null;
        if (headers != null) {
            asked = headers.firstValue("retry-after-ms").map(EmbeddingClient::parseLong)
                    .map(millis -> millis == null ? null : (millis + 999) / 1000)
                    .orElseGet(() -> headers.firstValue("retry-after").map(EmbeddingClient::parseLong).orElse(null));
        }
        if (asked == null) {
            Matcher matcher = RETRY_DELAY.matcher(errorBody == null ? "" : errorBody);
            if (matcher.find()) {
                asked = Long.parseLong(matcher.group(1));
            }
        }
        if (asked != null) {
            long seconds = asked + 1;
            return seconds > MAX_WAIT_SECONDS ? -1 : seconds;
        }
        return Math.min(MAX_WAIT_SECONDS, 2L << attempt);
    }

    private static Long parseLong(String value) {
        try {
            return Long.parseLong(value.strip());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void pause(long seconds) {
        try {
            Thread.sleep(seconds * 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Embedding interrupted", e);
        }
    }
}
