package com.example.english_app.dto.response.demo;

/** What one showcase account was given; the roadmap percentage is the second roadmap's progress as the app shows it. */
public record DemoShowcaseResponse(
        String email,
        String fullName,
        int activeDays,
        int firstRoadmapStageDays,
        int secondRoadmapStageDaysDone,
        int secondRoadmapPercent,
        int lessonsMissingFromCatalog,
        boolean paidPlan,
        long durationMs) {
}
