package com.example.english_app.exception;

import com.example.english_app.dto.response.ErrorResponse;
import com.example.english_app.dto.response.limit.RetryDetails;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerRetryTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void aSlowDownErrorCarriesRetryAfterInTheHeaderAndTheBody() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException(ErrorCode.CHAT_RATE_LIMIT, new RetryDetails(20)), new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(429);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("20");
        assertThat(response.getBody().getCode()).isEqualTo(9455);
        assertThat(response.getBody().getData()).isEqualTo(new RetryDetails(20));
    }

    @Test
    void otherErrorsHaveNoRetryAfter() {
        ResponseEntity<ErrorResponse> response = handler.handleAppException(
                new AppException(ErrorCode.QUOTA_EXCEEDED), new MockHttpServletRequest());

        assertThat(response.getHeaders().containsKey(HttpHeaders.RETRY_AFTER)).isFalse();
    }

    @Test
    void untilNextMinuteIsWithinOneMinute() {
        assertThat(RetryDetails.untilNextMinute().retryAfterSeconds()).isBetween(1, 60);
    }
}
