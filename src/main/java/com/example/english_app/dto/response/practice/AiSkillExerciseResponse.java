package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/** Strictly parsed internal contract returned by Gemini. It is never exposed directly to clients. */
public record AiSkillExerciseResponse(
        String title,
        String passage,
        String transcript,
        Short estimatedMinutes,
        List<Item> items) {

    public record Item(
            Short position,
            ExerciseItemType itemType,
            JsonNode prompt,
            JsonNode options,
            String expectedAnswer,
            JsonNode acceptedAnswers,
            String explanationVi) {

        public Item {
            prompt = nullIfJsonNull(prompt);
            options = nullIfJsonNull(options);
            acceptedAnswers = nullIfJsonNull(acceptedAnswers);
        }

        private static JsonNode nullIfJsonNull(JsonNode node) {
            return node == null || node.isNull() || node.isMissingNode() ? null : node;
        }
    }
}
