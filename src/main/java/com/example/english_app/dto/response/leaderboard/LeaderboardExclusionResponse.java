package com.example.english_app.dto.response.leaderboard;

import java.time.LocalDateTime;

public record LeaderboardExclusionResponse(Long userId, String fullName, String email, String reason,
                                           String excludedByName, LocalDateTime createdAt) {
}
