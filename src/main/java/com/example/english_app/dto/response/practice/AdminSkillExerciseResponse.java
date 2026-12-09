package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;

import java.time.LocalDateTime;
import java.util.List;
import com.example.english_app.entity.enums.ContentScope;
import com.fasterxml.jackson.annotation.JsonProperty;

public record AdminSkillExerciseResponse(
        Long id,
        PracticeSkill skill,
        CefrLevel cefrLevel,
        Short topicId,
        String topicName,
        Short grammarPointId,
        String grammarPointCode,
        String grammarPointName,
        String title,
        String passage,
        String transcript,
        String audioUrl,
        Short audioDurationSeconds,
        Short estimatedMinutes,
        ExerciseStatus status,
        Short version,
        Long previousVersionId,
        ExerciseOrigin origin,
        UserBrief createdBy,
        UserBrief publishedBy,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long lockVersion,
        List<AdminSkillExerciseItemResponse> items,
        ExerciseContentValidationResponse publishValidation,
        ContentScope contentScope) {

    public AdminSkillExerciseResponse(Long id, PracticeSkill skill, CefrLevel cefrLevel, Short topicId, String topicName,
            Short grammarPointId, String grammarPointCode, String grammarPointName, String title, String passage,
            String transcript, String audioUrl, Short audioDurationSeconds, Short estimatedMinutes, ExerciseStatus status,
            Short version, Long previousVersionId, ExerciseOrigin origin, UserBrief createdBy, UserBrief publishedBy,
            LocalDateTime publishedAt, LocalDateTime createdAt, LocalDateTime updatedAt, Long lockVersion,
            List<AdminSkillExerciseItemResponse> items, ExerciseContentValidationResponse publishValidation) {
        this(id, skill, cefrLevel, topicId, topicName, grammarPointId, grammarPointCode, grammarPointName, title, passage,
                transcript, audioUrl, audioDurationSeconds, estimatedMinutes, status, version, previousVersionId, origin,
                createdBy, publishedBy, publishedAt, createdAt, updatedAt, lockVersion, items, publishValidation, null);
    }

    public record UserBrief(Long id, String email, String fullName) {
    }

    @JsonProperty("sourceCode")
    public String sourceCode() {
        return origin == null ? null : origin.contentSourceCode();
    }
}
