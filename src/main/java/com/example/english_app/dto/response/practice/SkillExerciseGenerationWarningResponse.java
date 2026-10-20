package com.example.english_app.dto.response.practice;

public record SkillExerciseGenerationWarningResponse(
        int variant,
        Long exerciseId,
        String code,
        String message) {
}
