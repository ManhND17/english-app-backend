package com.example.english_app.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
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
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Object data;
}
