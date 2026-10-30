package com.example.english_app.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;

/**
 * End-of-roadmap report (final_assessment_design.md §4.4). {@code skills} and {@code overview} follow §4.1,
 * {@code recommendation} §5.1, {@code feedback} §4.3; feedback is null while {@code status} is PENDING.
 */
@Builder
public record FinalAssessmentResponse(
        Long id,
        Integer roadmapVersion,
        String status,
        boolean skipped,
        boolean placementSkipped,
        String cefrBefore,
        String cefrAfter,
        JsonNode skills,
        JsonNode overview,
        List<String> strengths,
        List<String> weaknesses,
        JsonNode feedback,
        String feedbackSource,
        JsonNode recommendation,
        Integer nextRoadmapVersion,
        LocalDateTime completedAt) {
}
