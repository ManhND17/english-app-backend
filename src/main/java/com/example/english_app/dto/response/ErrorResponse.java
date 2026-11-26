package com.example.english_app.dto.response;

import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ErrorResponse {
    private LocalDateTime timestamp;
    private int status;
    private String error;
    private int code;
    private String message;
    private String path;
    /** Error details for the client; left out of the body when absent. */
    @Schema(description = "Chi tiết theo mã lỗi, không có khi mã đó không kèm chi tiết. Lỗi hết lượt theo gói: "
            + "LimitDetails. Lỗi gửi quá nhanh hoặc hệ thống bận: RetryDetails (kèm header Retry-After)")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Object data;

    /** The one way to build an error body: status and code always come from the same {@link ErrorCode}. */
    public static ErrorResponse of(ErrorCode errorCode, String message, String path, Object data) {
        return ErrorResponse.builder()
                .timestamp(LocalDateTime.now())
                .status(errorCode.getHttpStatus().value())
                .error(errorCode.getHttpStatus().getReasonPhrase())
                .code(errorCode.getCode())
                .message(message != null ? message : errorCode.getMessage())
                .path(path)
                .data(data)
                .build();
    }
}
