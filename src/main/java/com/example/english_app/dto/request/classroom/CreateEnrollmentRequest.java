package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateEnrollmentRequest {

    @Size(max = 500, message = "Lời nhắn không được vượt quá 500 ký tự")
    private String message;
}

