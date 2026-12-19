package com.example.english_app.dto.request.demo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DemoRoadmapCompletionRequest(@NotBlank @Email @Size(max = 150) String email) {
}
