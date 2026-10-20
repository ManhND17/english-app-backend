package com.example.english_app.dto.response.practice;

import java.util.List;

public record SkillExerciseGenerationFailureResponse(
        int variant,
        String reasonCode,
        String reason,
        List<ExerciseContentIssueResponse> validationErrors) {
}
