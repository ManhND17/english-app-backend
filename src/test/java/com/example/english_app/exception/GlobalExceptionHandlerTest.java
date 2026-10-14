package com.example.english_app.exception;

import com.example.english_app.dto.response.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/student/assignments/5/submit");

    @Test
    void errorDetailsAreReturnedAsData() throws Exception {
        Map<String, List<Long>> missing = Map.of("missingVocabularyIds", List.of(41L, 42L));

        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                ErrorCode.VOCABULARY_ASSIGNMENT_INCOMPLETE.toException(missing), request);

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().getCode()).isEqualTo(9014);
        assertThat(objectMapper.valueToTree(response.getBody()).path("data").path("missingVocabularyIds"))
                .hasSize(2);
    }

    @Test
    void errorsWithoutDetailsLeaveDataOutOfTheBody() throws Exception {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(ErrorCode.TOPIC_NOT_FOUND.toException(), request);

        assertThat(objectMapper.writeValueAsString(response.getBody())).doesNotContain("\"data\"");
    }
}
