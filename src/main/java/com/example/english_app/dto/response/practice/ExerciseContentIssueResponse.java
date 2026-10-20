package com.example.english_app.dto.response.practice;

public record ExerciseContentIssueResponse(
        String code,
        String field,
        Short itemPosition,
        String message) {
}
