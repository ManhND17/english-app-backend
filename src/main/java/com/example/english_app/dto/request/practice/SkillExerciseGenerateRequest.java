package com.example.english_app.dto.request.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SkillExerciseGenerateRequest(
        @NotNull(message = "Kỹ năng không được để trống")
        PracticeSkill skill,

        @NotNull(message = "Trình độ CEFR không được để trống")
        CefrLevel cefr,

        Short topicId,

        Short grammarPointId,

        @NotNull(message = "Số bài cần sinh không được để trống")
        @Min(value = 1, message = "Mỗi lần chỉ được sinh từ 1 đến 3 bài")
        @Max(value = 3, message = "Mỗi lần chỉ được sinh từ 1 đến 3 bài")
        Integer count) {
}
