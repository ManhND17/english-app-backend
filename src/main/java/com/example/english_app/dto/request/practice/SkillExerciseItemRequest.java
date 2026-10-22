package com.example.english_app.dto.request.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SkillExerciseItemRequest(
        @NotNull(message = "Vị trí câu hỏi không được để trống")
        @Min(value = 1, message = "Vị trí câu hỏi phải từ 1 đến 8")
        @Max(value = 8, message = "Vị trí câu hỏi phải từ 1 đến 8")
        Short position,

        @NotNull(message = "Loại câu hỏi không được để trống")
        ExerciseItemType itemType,

        @NotNull(message = "Nội dung câu hỏi không được để trống")
        JsonNode prompt,

        JsonNode options,

        @NotBlank(message = "Đáp án chuẩn không được để trống")
        @Size(max = 500, message = "Đáp án chuẩn tối đa 500 ký tự")
        String expectedAnswer,

        JsonNode acceptedAnswers,

        String explanationVi) {

    public SkillExerciseItemRequest {
        prompt = nullIfJsonNull(prompt);
        options = nullIfJsonNull(options);
        acceptedAnswers = nullIfJsonNull(acceptedAnswers);
    }

    private static JsonNode nullIfJsonNull(JsonNode node) {
        return node == null || node.isNull() || node.isMissingNode() ? null : node;
    }
}
