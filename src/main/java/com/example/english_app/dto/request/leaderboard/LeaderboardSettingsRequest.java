package com.example.english_app.dto.request.leaderboard;

import lombok.Data;

/** Each field is optional; a null field is left unchanged. */
@Data
public class LeaderboardSettingsRequest {
    private Boolean visible;
    private Boolean notificationsEnabled;
}
