package com.example.english_app.dto.response.demo;

public record DemoRoadmapCompletionResponse(
        String email,
        int roadmapVersion,
        int itemsCompleted,
        int studyDays,
        int calendarDays,
        int percentCompleted,
        int missingContent,
        long durationMs) {
}
