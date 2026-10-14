package com.example.english_app.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MinigameRoundStartRequest {
    @NotNull(message = "Vocabulary ID is required")
    private Long vocabularyId;
}
