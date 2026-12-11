package com.example.english_app.service.integration;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import com.example.english_app.entity.enums.PartOfSpeech;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.example.english_app.dto.response.AiVocabularyResponse;
import com.example.english_app.dto.response.practice.AiSkillExerciseResponse;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiTextService {
    @Value("${gemini.api-key:}")
    private String apiKey;

    @Value("${gemini.api-url:https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent}")
    private String geminiApiUrl;

    private final ObjectMapper objectMapper;
    private RestClient restClient = RestClient.builder()
            .requestFactory(timeouts(Duration.ofSeconds(60)))
            .build();

    void setRestClient(RestClient restClient) {
        this.restClient = restClient;
    }

    void setApiConfig(String apiKey, String geminiApiUrl) {
        this.apiKey = apiKey;
        this.geminiApiUrl = geminiApiUrl;
    }

    public AiVocabularyResponse generateVocabularyData(String word, String topic, String cefr) {
        String prompt = String.format(
                "Generate JSON for the English word '%s' in topic '%s', CEFR '%s'. " +
                        "partsOfSpeech lists, main one first, only the parts of speech of the sense given in definitionVi, each one of: " +
                        Arrays.stream(PartOfSpeech.values()).map(Enum::name).collect(Collectors.joining(", ")) + ". " +
                        "JSON must exactly follow this schema and contain ONLY JSON (no markdown tags): " +
                        "{ \"ipaTranscription\": \"...\", \"definitionVi\": \"...\", \"nuanceNote\": \"...\", " +
                        "\"partsOfSpeech\": [\"NOUN\"], " +
                        "\"exampleSentencesJson\": [ {\"en\": \"...\", \"vi\": \"...\"} ], " +
                        "\"collocationJson\": [ {\"collocation\": \"...\", \"vi\": \"...\"} ], " +
                        "\"dialogueJson\": [ {\"speaker\": \"A\", \"en\": \"...\", \"vi\": \"...\"} ] }",
                word, topic, cefr);

        return generateJson(prompt, AiVocabularyResponse.class, false, ErrorCode.VOCABULARY_GENERATION_FAILED);
    }

    /** Generates one skill exercise. Validation and the single correction retry belong to the caller. */
    public AiSkillExerciseResponse generateSkillExercise(String prompt) {
        return generateJson(prompt, AiSkillExerciseResponse.class, true,
                ErrorCode.SKILL_EXERCISE_GENERATION_FAILED);
    }

    /**
     * Feedback of an end-of-roadmap report as a JSON object. Checking it belongs to the caller; it is not charged to
     * the student's AI quota (spec §5.3).
     */
    public JsonNode generateFinalFeedback(String prompt) {
        return generateJson(prompt, JsonNode.class, true, ErrorCode.SYSTEM_ERROR);
    }

    private <T> T generateJson(
            String prompt,
            Class<T> responseType,
            boolean strictSchema,
            ErrorCode failureCode) {
        Map<String, Object> generationConfig = strictSchema
                ? Map.of("responseMimeType", "application/json", "temperature", 0.35)
                : Map.of("responseMimeType", "application/json");
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", generationConfig);

        int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                // Key in a header, not in the URL, so it never ends up in access or error logs.
                Map<?, ?> response = restClient.post()
                        .uri(geminiApiUrl)
                        .header("x-goog-api-key", apiKey)
                        .body(requestBody)
                        .retrieve()
                        .body(Map.class);
                String json = extractCandidateText(response);
                var reader = objectMapper.readerFor(responseType);
                if (strictSchema) {
                    reader = reader.with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
                }
                return reader.readValue(stripMarkdownFence(json));
            } catch (RestClientResponseException exception) {
                int status = exception.getStatusCode().value();
                boolean isTransient = status == 503 || status == 429 || (status >= 500 && status < 600);
                if (!isTransient || attempt == maxAttempts) {
                    log.error("Gemini JSON generation failed for {} with HTTP {} on attempt {}/{}: {}",
                            responseType.getSimpleName(), status, attempt, maxAttempts, exception.getMessage());
                    throw failureCode.toException();
                }
                long delayMs = calculateBackoffMs(attempt);
                log.warn("Gemini HTTP {} transient error for {} on attempt {}/{}. Retrying in {}ms...",
                        status, responseType.getSimpleName(), attempt, maxAttempts, delayMs);
                sleepQuietly(delayMs);
            } catch (ResourceAccessException exception) {
                if (attempt == maxAttempts) {
                    log.error("Gemini network error for {} on attempt {}/{}: {}",
                            responseType.getSimpleName(), attempt, maxAttempts, exception.getMessage());
                    throw failureCode.toException();
                }
                long delayMs = calculateBackoffMs(attempt);
                log.warn("Gemini network transient error for {} on attempt {}/{}: {}. Retrying in {}ms...",
                        responseType.getSimpleName(), attempt, maxAttempts, exception.getMessage(), delayMs);
                sleepQuietly(delayMs);
            } catch (Exception exception) {
                // Do not log the prompt, generated content or API key.
                log.error("Gemini JSON generation failed for {}: {}",
                        responseType.getSimpleName(), exception.getMessage());
                throw failureCode.toException();
            }
        }
        throw failureCode.toException();
    }

    private static long calculateBackoffMs(int attempt) {
        long base = (long) Math.pow(2, attempt - 1) * 1200L;
        long jitter = ThreadLocalRandom.current().nextLong(400L);
        return base + jitter;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String extractCandidateText(Map<?, ?> response) {
        if (response == null) {
            throw new IllegalStateException("Gemini returned an empty response");
        }
        List<?> candidates = asNonEmptyList(response.get("candidates"), "candidates");
        Map<?, ?> candidate = asMap(candidates.getFirst(), "candidate");
        Map<?, ?> content = asMap(candidate.get("content"), "content");
        List<?> parts = asNonEmptyList(content.get("parts"), "parts");
        Map<?, ?> part = asMap(parts.getFirst(), "part");
        Object text = part.get("text");
        if (!(text instanceof String value) || value.isBlank()) {
            throw new IllegalStateException("Gemini returned no JSON text");
        }
        return value;
    }

    private static List<?> asNonEmptyList(Object value, String field) {
        if (!(value instanceof List<?> list) || list.isEmpty()) {
            throw new IllegalStateException("Gemini response has no " + field);
        }
        return list;
    }

    private static Map<?, ?> asMap(Object value, String field) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalStateException("Gemini response has invalid " + field);
        }
        return map;
    }

    private static String stripMarkdownFence(String value) {
        String stripped = value.trim();
        if (stripped.startsWith("```json")) {
            stripped = stripped.substring(7);
        } else if (stripped.startsWith("```")) {
            stripped = stripped.substring(3);
        }
        if (stripped.endsWith("```")) {
            stripped = stripped.substring(0, stripped.length() - 3);
        }
        return stripped.trim();
    }

    private static SimpleClientHttpRequestFactory timeouts(Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(read);
        return factory;
    }
}

