package com.example.english_app.dto.response.leaderboard;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class LeaderboardSummaryResponse {
    private boolean visible;
    private LeaderboardMeResponse xpWeekly;
    private LeaderboardMeResponse studyTimeWeekly;
}
