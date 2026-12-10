package com.example.english_app.dto.request.demo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DemoShowcaseRequest(
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Size(min = 8, max = 100) String password) {
}
