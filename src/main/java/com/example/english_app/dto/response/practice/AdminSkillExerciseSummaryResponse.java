package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;

import java.time.LocalDateTime;
import com.example.english_app.entity.enums.ContentScope;
import com.fasterxml.jackson.annotation.JsonProperty;

public record AdminSkillExerciseSummaryResponse(
        Long id,
        PracticeSkill skill,
        CefrLevel cefrLevel,
        Short topicId,
        String topicName,
        Short grammarPointId,
        String grammarPointCode,
        String title,
        Short estimatedMinutes,
        ExerciseStatus status,
        Short version,
        Long previousVersionId,
        ExerciseOrigin origin,
        Long createdById,
        Long publishedById,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long lockVersion,
        ContentScope contentScope) {

    @JsonProperty("sourceCode")
    public String sourceCode() {
        return origin == null ? null : origin.contentSourceCode();
    }
}
