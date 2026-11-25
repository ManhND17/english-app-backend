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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Gemini batchEmbedContents. Chunks and questions use different task types, as the model expects. */
@Slf4j
@Component
public class EmbeddingClient {

    static final int MAX_BATCH = 100;
    private static final int MAX_TRIES = 4;

    private final TutorProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public EmbeddingClient(TutorProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public List<float[]> embedDocuments(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += MAX_BATCH) {
            vectors.addAll(embed(texts.subList(from, Math.min(texts.size(), from + MAX_BATCH)), "RETRIEVAL_DOCUMENT"));
        }
        return vectors;
    }

    public float[] embedQuery(String text) {
        return embed(List.of(text), "RETRIEVAL_QUERY").getFirst();
    }

    private List<float[]> embed(List<String> texts, String taskType) {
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
            if (!retryable || attempt == MAX_TRIES) {
                String error = response.body() == null ? "" : response.body();
                throw new TutorAiException("Gemini embedding returned HTTP " + response.statusCode() + ": "
                        + error.substring(0, Math.min(300, error.length())));
            }
            pause(attempt);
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

    private static void pause(int attempt) {
        try {
            Thread.sleep(1000L << attempt);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Gemini embedding interrupted", e);
        }
    }
}
