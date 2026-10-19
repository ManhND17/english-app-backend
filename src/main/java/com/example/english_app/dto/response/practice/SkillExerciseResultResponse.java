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

/** A submitted attempt: score, every question graded with its explanation, and (listening) the transcript. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SkillExerciseResultResponse {
    private Long attemptId;
    private Short attemptNo;
    private Long exerciseId;
    private PracticeSkill skill;
    private CefrLevel cefrLevel;
    private String title;

    private Short score;
    private Short correctCount;
    private Short totalCount;
    private Integer durationSeconds;
    private Short listenCount;
    private LocalDateTime startedAt;
    private LocalDateTime submittedAt;

    private String passage;
    private String transcript;
    private String audioUrl;

    private List<SkillExerciseItemResultResponse> items;
}
