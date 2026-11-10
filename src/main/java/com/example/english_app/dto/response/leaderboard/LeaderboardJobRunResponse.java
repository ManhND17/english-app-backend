package com.example.english_app.dto.response.leaderboard;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record LeaderboardJobRunResponse(Long id, String jobType, LocalDate runDate, String status, boolean dryRun,
                                        int globalNotifications, int courseCount, int courseNotifications,
                                        String error, LocalDateTime startedAt, LocalDateTime finishedAt) {
}
