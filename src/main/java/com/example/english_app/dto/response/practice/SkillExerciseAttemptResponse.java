package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * An open attempt: the exercise content and its questions, without answers, explanations or (listening) the
 * transcript. Those come with {@link SkillExerciseResultResponse} after submitting.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SkillExerciseAttemptResponse {
    private Long attemptId;
    private Short attemptNo;
    private LocalDateTime startedAt;

    private Long exerciseId;
    private PracticeSkill skill;
    private CefrLevel cefrLevel;
    private String title;
    private String topicName;
    private String grammarPointName;
    /** Reading: the text. Grammar: the rule reminder. */
    private String passage;
    private String audioUrl;
    private Short audioDurationSeconds;
    /** Listening: plays allowed before the attempt weighs less. */
    private Integer maxListens;
    private Short estimatedMinutes;

    private List<SkillExerciseItemResponse> items;
}
