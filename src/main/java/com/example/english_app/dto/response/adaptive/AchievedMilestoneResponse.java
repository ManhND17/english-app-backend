package com.example.english_app.dto.response.adaptive;

import java.time.LocalDateTime;
import java.util.Map;

public record AchievedMilestoneResponse(
        String type,
        String key,
        LocalDateTime achievedAt,
        Map<String, Object> payload) {
}
