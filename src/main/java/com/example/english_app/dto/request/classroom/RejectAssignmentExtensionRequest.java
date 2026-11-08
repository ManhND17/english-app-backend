package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RejectAssignmentExtensionRequest {

    @Size(max = 500, message = "Lý do từ chối tối đa 500 ký tự")
    private String note;
}

