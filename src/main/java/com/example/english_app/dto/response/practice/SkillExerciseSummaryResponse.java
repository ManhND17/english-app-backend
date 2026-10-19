package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** A published exercise in the student's list, with the student's own results on it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SkillExerciseSummaryResponse {
    private Long id;
    private PracticeSkill skill;
    private CefrLevel cefrLevel;
    private String title;
    private Short topicId;
    private String topicName;
    private Short grammarPointId;
    private String grammarPointName;
    private Short estimatedMinutes;
    private Short audioDurationSeconds;

    /** Null until the student has submitted it once. */
    private Short bestScore;
    private long submittedCount;
    private LocalDateTime lastSubmittedAt;
}
