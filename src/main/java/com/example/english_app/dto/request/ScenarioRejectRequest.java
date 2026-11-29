package com.example.english_app.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ScenarioRejectRequest(@NotBlank @Size(max = 500) String note) {
}
