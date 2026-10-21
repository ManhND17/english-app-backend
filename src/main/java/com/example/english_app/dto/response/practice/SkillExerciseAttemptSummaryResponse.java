package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExerciseAttempt;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One submitted attempt in the student's history. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillExerciseAttemptSummaryResponse {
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
    private LocalDateTime submittedAt;

    public static SkillExerciseAttemptSummaryResponse from(SkillExerciseAttempt attempt) {
        return SkillExerciseAttemptSummaryResponse.builder()
                .attemptId(attempt.getId())
                .attemptNo(attempt.getAttemptNo())
                .exerciseId(attempt.getExercise().getId())
                .skill(attempt.getExercise().getSkill())
                .cefrLevel(attempt.getExercise().getCefrLevel())
                .title(attempt.getExercise().getTitle())
                .score(attempt.getScore())
                .correctCount(attempt.getCorrectCount())
                .totalCount(attempt.getTotalCount())
                .durationSeconds(attempt.getDurationSeconds())
                .submittedAt(attempt.getSubmittedAt())
                .build();
    }
}
