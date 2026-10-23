package com.example.english_app.exception;

import com.example.english_app.dto.response.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.Arrays;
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

    @Test
    void everyErrorCodeHasItsOwnNumber() {
        assertThat(Arrays.stream(ErrorCode.values()).map(ErrorCode::getCode)).doesNotHaveDuplicates();
    }

    @Test
    void frameworkErrorsAreClientErrorsWithTheirOwnCode() {
        assertError(handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("PATCH"), request),
                ErrorCode.METHOD_NOT_ALLOWED, 405);
        assertError(handler.handleMissingPart(new MissingServletRequestPartException("file"), request),
                ErrorCode.MISSING_REQUEST_PART, 400);
        assertError(handler.handleMissingParam(new MissingServletRequestParameterException("word", "String"), request),
                ErrorCode.MISSING_PARAMETER, 400);
        assertError(handler.handleDataIntegrityViolation(new DataIntegrityViolationException("duplicate key"), request),
                ErrorCode.DATA_CONFLICT, 409);
        assertError(handler.handleOptimisticLock(new OptimisticLockingFailureException("stale"), request),
                ErrorCode.CONCURRENT_UPDATE, 409);
    }

    @Test
    void securityFilterErrorsGetTheSameBody() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ApiErrorWriter(objectMapper).write(request, response, ErrorCode.INVALID_TOKEN);

        assertThat(response.getStatus()).isEqualTo(401);
        ErrorResponse body = objectMapper.readValue(response.getContentAsString(), ErrorResponse.class);
        assertThat(body.getCode()).isEqualTo(ErrorCode.INVALID_TOKEN.getCode());
        assertThat(body.getMessage()).isEqualTo(ErrorCode.INVALID_TOKEN.getMessage());
        assertThat(body.getPath()).isEqualTo(request.getRequestURI());
    }

    private static void assertError(ResponseEntity<ErrorResponse> response, ErrorCode errorCode, int status) {
        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat(errorCode.getHttpStatus().value()).isEqualTo(status);
        assertThat(response.getBody().getCode()).isEqualTo(errorCode.getCode());
        assertThat(response.getBody().getStatus()).isEqualTo(status);
    }
}
