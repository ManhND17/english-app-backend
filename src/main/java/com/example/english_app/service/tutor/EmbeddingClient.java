package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Gemini batchEmbedContents. Chunks and questions use different task types, as the model expects. */
@Slf4j
@Component
public class EmbeddingClient {

    static final int MAX_BATCH = 100;
    private static final int MAX_TRIES = 6;
    private static final int QUERY_TRIES = 2;
    private static final long MAX_WAIT_SECONDS = 65;
    // "retryDelay": "34s" in the RetryInfo detail of a 429 answer.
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
            vectors.addAll(embed(texts.subList(from, Math.min(texts.size(), from + batch)), "RETRIEVAL_DOCUMENT",
                    MAX_TRIES));
        }
        return vectors;
    }

    public float[] embedQuery(String text) {
        // Someone is waiting for the answer: one quick retry, then the answer goes on without sources.
        return embed(List.of(text), "RETRIEVAL_QUERY", QUERY_TRIES).getFirst();
    }

    private List<float[]> embed(List<String> texts, String taskType, int maxTries) {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new TutorAiException("Tutor Gemini API key is not configured");
        }
        String model = "models/" + properties.getEmbeddingModel();
        List<Map<String, Object>> requests = texts.stream()
                .map(text -> Map.<String, Object>of(
                        "model", model,
                        "content", Map.of("parts", List.of(Map.of("text", text))),
                        "taskType", taskType,
                        "outputDimensionality", properties.getEmbeddingDimensions()))
                .toList();
        String body;
        try {
            body = objectMapper.writeValueAsString(Map.of("requests", requests));
        } catch (IOException e) {
            throw new TutorAiException("Cannot encode embedding request", e);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        properties.getApiBaseUrl() + "/" + model + ":batchEmbedContents"))
                .timeout(Duration.ofSeconds(60))
                .header("x-goog-api-key", properties.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        for (int attempt = 1; ; attempt++) {
            HttpResponse<String> response = send(request);
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return vectors(response.body(), texts.size());
            }
            boolean retryable = response.statusCode() == 429 || response.statusCode() >= 500;
            String error = response.body() == null ? "" : response.body();
            long wait = maxTries == QUERY_TRIES ? 1 : waitSeconds(error, attempt);
            if (!retryable || attempt >= maxTries || wait < 0) {
                throw new TutorAiException("Gemini embedding returned HTTP " + response.statusCode() + ": "
                        + error.substring(0, Math.min(300, error.length())));
            }
            log.info("Gemini embedding answered HTTP {}; retrying in {}s (attempt {}/{})", response.statusCode(), wait,
                    attempt, maxTries);
            pause(wait);
        }
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new TutorAiException("Gemini embedding request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Gemini embedding interrupted", e);
        }
    }

    private List<float[]> vectors(String body, int expected) {
        try {
            JsonNode embeddings = objectMapper.readTree(body).path("embeddings");
            if (embeddings.size() != expected) {
                throw new TutorAiException("Gemini returned " + embeddings.size() + " embeddings for " + expected);
            }
            List<float[]> vectors = new ArrayList<>(expected);
            for (JsonNode embedding : embeddings) {
                JsonNode values = embedding.path("values");
                if (values.size() != properties.getEmbeddingDimensions()) {
                    throw new TutorAiException("Embedding has " + values.size() + " dimensions");
                }
                float[] vector = new float[values.size()];
                for (int i = 0; i < vector.length; i++) {
                    vector[i] = (float) values.get(i).asDouble();
                }
                vectors.add(vector);
            }
            return vectors;
        } catch (IOException e) {
            throw new TutorAiException("Cannot read embedding response", e);
        }
    }

    /**
     * Seconds to wait before trying again: what Gemini asks for after a per-minute quota, otherwise a growing backoff.
     * A longer delay means a daily quota (1,000 texts on the free tier): -1, so the run ends at once and the next
     * hourly run continues from there.
     */
    static long waitSeconds(String errorBody, int attempt) {
        Matcher matcher = RETRY_DELAY.matcher(errorBody == null ? "" : errorBody);
        if (matcher.find()) {
            long seconds = Long.parseLong(matcher.group(1)) + 1;
            return seconds > MAX_WAIT_SECONDS ? -1 : seconds;
        }
        return Math.min(MAX_WAIT_SECONDS, 2L << attempt);
    }

    private static void pause(long seconds) {
        try {
            Thread.sleep(seconds * 1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Gemini embedding interrupted", e);
        }
    }
}
