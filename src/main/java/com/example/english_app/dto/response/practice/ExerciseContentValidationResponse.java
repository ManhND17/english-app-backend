package com.example.english_app.dto.response.practice;

import java.util.List;

public record ExerciseContentValidationResponse(
        boolean valid,
        List<ExerciseContentIssueResponse> errors,
        List<ExerciseContentIssueResponse> warnings) {
}
