package com.example.english_app.dto.response.leaderboard;

import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class GlobalLeaderboardResponse {
    private LeaderboardMetric metric;
    private LeaderboardPeriod period;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    /** Null for ALL_TIME. */
    private LocalDateTime resetsAt;
    private long totalParticipants;
    private List<LeaderboardEntryResponse> top;
    /** Neighbours of the viewer that are not already in {@code top}; empty for non-students. */
    private List<LeaderboardEntryResponse> around;
    /** Null for non-student viewers. */
    private LeaderboardMeResponse me;
}
