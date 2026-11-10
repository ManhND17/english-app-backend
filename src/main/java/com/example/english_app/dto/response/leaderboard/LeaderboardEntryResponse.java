package com.example.english_app.dto.response.leaderboard;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class LeaderboardEntryResponse {
    private int rank;
    private Long userId;
    private String displayName;
    private String avatarUrl;
    /** XP for metric XP, minutes for metric STUDY_TIME. */
    private long score;
    private boolean currentViewer;
    /** Set only for teacher viewers: the entry belongs to a student of one of their courses. */
    private boolean myStudent;
}
