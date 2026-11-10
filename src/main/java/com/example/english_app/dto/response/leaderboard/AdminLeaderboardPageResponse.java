package com.example.english_app.dto.response.leaderboard;

import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** {@code totalParticipants} counts everyone ranked; {@code matched} only those matching the search. */
public record AdminLeaderboardPageResponse(LeaderboardMetric metric, LeaderboardPeriod period, LocalDate periodStart,
                                           LocalDate periodEnd, LocalDateTime resetsAt, long totalParticipants,
                                           long matched, int page, int size,
                                           List<AdminLeaderboardEntryResponse> entries) {
}
