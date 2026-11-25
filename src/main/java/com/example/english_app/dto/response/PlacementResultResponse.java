package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlacementResultResponse {

    private String cefrLevel;
    private String assessmentType;
    private String assessmentDisclaimer;
    private int totalQuestions;
    private int correctAnswers;

    private Short vocabScore;
    private Short grammarScore;
    private Short readingScore;
    private Short listeningScore;
    private Short pronunciationScore;

    private Map<String, Short> radarChartData;
    private Map<String, SkillResult> skills;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkillResult {
        private String cefr;
        /** Bayesian test: position on the CEFR scale (0-100); staircase: share of right answers. */
        private Short score;
        /** Bayesian test only (not pronunciation): ability on the Elo scale (A1 = 800 ... C2 = 1550). */
        private Double ability;
        /** Uncertainty of {@code ability}; about 1.6 x this either side covers the true ability 90% of the time. */
        private Double posteriorSd;
        /** Probability of each CEFR level for this skill. */
        private Map<String, Double> cefrProbabilities;
        private Integer answeredCount;
    }

    /** {@code BAYES_1PL_V1} or {@code STAIRCASE}; null for older results. */
    private String assessmentModel;

    private String message;
    private String cefrDescription;
    private List<String> strengths;
    private List<String> weaknesses;
    
    private boolean roadmapGenerated;
    private List<String> suggestedModules;
    private List<String> diagnosticTips;
}
