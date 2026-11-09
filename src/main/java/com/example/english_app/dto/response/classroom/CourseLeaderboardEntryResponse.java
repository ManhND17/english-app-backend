package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseLeaderboardEntryResponse {
    private int rank;
    private Long studentId;
    private String displayName;
    private String email;
    private String avatarUrl;
    private int submittedCount;
    private int totalAssignments;
    private double completionRate;
    private double averageScore;
    private double leaderboardScore;
    private long studyMinutes;
    private long xpEarned;
    private LocalDateTime lastSubmittedAt;
    private Boolean isCurrentViewer;
    private String badge;
}
