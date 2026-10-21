package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.PracticeSkill;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** A student's reading, listening and grammar practice for the teacher: one entry per skill, always all three. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentSkillPracticeResponse {
    private List<Skill> skills;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Skill {
        private PracticeSkill skill;
        /** Submitted attempts, repeats included. */
        private long attemptCount;
        /** Different exercises submitted at least once. */
        private long exerciseCount;
        /** Mean score of the submitted attempts, 0–100; null before the first one. */
        private Integer averageScore;
        private LocalDateTime lastSubmittedAt;
    }
}
