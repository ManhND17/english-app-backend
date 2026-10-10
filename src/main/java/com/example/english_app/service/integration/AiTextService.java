package com.example.english_app.service.integration;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.example.english_app.dto.response.AiVocabularyResponse;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiTextService {
    @Value("${gemini.api-key}")
    private String apiKey;

    @Value("${gemini.api-url}")
    private String geminiApiUrl;

    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.builder()
            .requestFactory(timeouts(Duration.ofSeconds(60)))
            .build();

    public AiVocabularyResponse generateVocabularyData(String word, String topic, String cefr) {
        String prompt = String.format(
                "Generate JSON for the English word '%s' in topic '%s', CEFR '%s'. " +
                        "JSON must exactly follow this schema and contain ONLY JSON (no markdown tags): " +
                        "{ \"ipaTranscription\": \"...\", \"definitionVi\": \"...\", \"nuanceNote\": \"...\", " +
                        "\"exampleSentencesJson\": [ {\"en\": \"...\", \"vi\": \"...\"} ], " +
                        "\"collocationJson\": [ {\"collocation\": \"...\", \"vi\": \"...\"} ], " +
                        "\"dialogueJson\": [ {\"speaker\": \"A\", \"en\": \"...\", \"vi\": \"...\"} ] }",
                word, topic, cefr);

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("responseMimeType", "application/json"));

        try {
            // Key in a header, not in the URL, so it never ends up in access or error logs.
            Map<?, ?> response = restClient.post()
                    .uri(geminiApiUrl)
                    .header("x-goog-api-key", apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(Map.class);

            List<?> candidates = (List<?>) response.get("candidates");
            Map<?, ?> candidate = (Map<?, ?>) candidates.get(0);
            Map<?, ?> content = (Map<?, ?>) candidate.get("content");
            List<?> parts = (List<?>) content.get("parts");
            Map<?, ?> part = (Map<?, ?>) parts.get(0);
            String jsonString = (String) part.get("text");

            jsonString = jsonString.replaceAll("```json", "").replaceAll("```", "").trim();
            return objectMapper.readValue(jsonString, AiVocabularyResponse.class);
        } catch (Exception e) {
            log.error("Gemini vocabulary generation failed: {}", e.getMessage());
            throw ErrorCode.VOCABULARY_GENERATION_FAILED.toException();
        }
    }

    private static SimpleClientHttpRequestFactory timeouts(Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(read);
        return factory;
    }
}

