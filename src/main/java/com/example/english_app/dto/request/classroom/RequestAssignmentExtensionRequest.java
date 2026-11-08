package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestAssignmentExtensionRequest {

    @NotNull(message = "Hạn nộp xin gia hạn không được để trống")
    private LocalDateTime requestedDeadline;

    @Size(max = 500, message = "Lý do xin gia hạn tối đa 500 ký tự")
    private String reason;
}

