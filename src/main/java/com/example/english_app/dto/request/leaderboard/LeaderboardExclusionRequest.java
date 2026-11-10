package com.example.english_app.dto.request.leaderboard;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LeaderboardExclusionRequest {
    @NotNull
    private Long userId;

    @NotBlank
    @Size(max = 500)
    private String reason;
}
