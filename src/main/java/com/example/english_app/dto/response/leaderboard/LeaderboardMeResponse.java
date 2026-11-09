package com.example.english_app.dto.response.leaderboard;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class LeaderboardMeResponse {
    /** Null when the viewer has no score in the period (or opted out). */
    private Integer rank;
    private long score;
    /** Score still needed to pass the nearest person above; null for first place or when unknown. */
    private Long gapToNext;
    /** True when the viewer opted out of leaderboards. */
    private boolean hidden;
}
