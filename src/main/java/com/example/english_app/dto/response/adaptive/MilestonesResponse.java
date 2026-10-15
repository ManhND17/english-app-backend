package com.example.english_app.dto.response.adaptive;

import java.util.List;

public record MilestonesResponse(
        List<AchievedMilestoneResponse> achieved,
        List<UpcomingMilestoneResponse> upcoming) {
}
