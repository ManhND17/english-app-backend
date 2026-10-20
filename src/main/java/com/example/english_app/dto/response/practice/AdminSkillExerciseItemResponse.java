package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.databind.JsonNode;

public record AdminSkillExerciseItemResponse(
        Long id,
        Short position,
        ExerciseItemType itemType,
        JsonNode prompt,
        JsonNode options,
        String expectedAnswer,
        JsonNode acceptedAnswers,
        String explanationVi) {
}
