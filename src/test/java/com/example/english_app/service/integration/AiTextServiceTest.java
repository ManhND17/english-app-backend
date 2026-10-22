package com.example.english_app.service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.example.english_app.dto.response.practice.AiSkillExerciseResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;

class AiTextServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockRestServiceServer mockServer;
    private AiTextService aiTextService;

    private static final String TEST_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent";
    private static final String TEST_KEY = "test-api-key";

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        aiTextService = new AiTextService(objectMapper);
        aiTextService.setRestClient(builder.build());
        aiTextService.setApiConfig(TEST_KEY, TEST_URL);
    }

    @Test
    void retriesAndSucceedsOn503Spike() {
        String successGeminiResponse = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {
                            "text": "{\\"title\\":\\"Past Tense Practice\\",\\"passage\\":null,\\"transcript\\":null,\\"estimatedMinutes\\":5,\\"items\\":[]}"
                          }
                        ]
                      }
                    }
                  ]
                }
                """;

        mockServer.expect(requestTo(TEST_URL))
                .andExpect(header("x-goog-api-key", TEST_KEY))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"code\":503,\"message\":\"This model is currently experiencing high demand.\",\"status\":\"UNAVAILABLE\"}}"));

        mockServer.expect(requestTo(TEST_URL))
                .andExpect(header("x-goog-api-key", TEST_KEY))
                .andRespond(withSuccess(successGeminiResponse, MediaType.APPLICATION_JSON));

        AiSkillExerciseResponse response = aiTextService.generateSkillExercise("generate practice");

        assertThat(response).isNotNull();
        assertThat(response.title()).isEqualTo("Past Tense Practice");
        assertThat(response.estimatedMinutes()).isEqualTo((short) 5);
        mockServer.verify();
    }

    @Test
    void failsAfter3RetriesWhen503Persists() {
        for (int i = 0; i < 3; i++) {
            mockServer.expect(requestTo(TEST_URL))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body("{\"error\":{\"code\":503,\"message\":\"High demand\"}}"));
        }

        assertThatThrownBy(() -> aiTextService.generateSkillExercise("generate practice"))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_EXERCISE_GENERATION_FAILED));

        mockServer.verify();
    }

    @Test
    void doesNotRetryOnNonTransientClientError() {
        mockServer.expect(requestTo(TEST_URL))
                .andRespond(withBadRequest()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"code\":400,\"message\":\"Bad Request\"}}"));

        assertThatThrownBy(() -> aiTextService.generateSkillExercise("generate practice"))
                .isInstanceOf(AppException.class)
                .satisfies(e -> assertThat(((AppException) e).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_EXERCISE_GENERATION_FAILED));

        mockServer.verify();
    }
}
