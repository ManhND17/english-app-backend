package com.example.english_app.dto.response.assessment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FinalTestCompleteResponse {

    private Long assessmentId;
    private String overallCefr;
    private List<SkillResult> skills;
    /** {@code BAYES_1PL_V1} or {@code STAIRCASE}. */
    private String assessmentModel;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkillResult {
        private String skill;
        private String cefr;
        private short score;
        /** Bayesian test only (not pronunciation): ability on the Elo scale and its SD. */
        private Double ability;
        private Double posteriorSd;
    }
}

