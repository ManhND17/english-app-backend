package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;

import java.time.LocalDateTime;
import java.util.List;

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
        ExerciseContentValidationResponse publishValidation) {

    public record UserBrief(Long id, String email, String fullName) {
    }
}
