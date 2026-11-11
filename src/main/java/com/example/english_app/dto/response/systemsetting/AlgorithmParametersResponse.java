package com.example.english_app.dto.response.systemsetting;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;

import java.util.List;
import java.util.Map;

/**
 * Read-only view of the learning algorithms' parameters, taken from the values the code actually uses. They are
 * calibrated, so they are shown to admins but deliberately cannot be edited here.
 */
public record AlgorithmParametersResponse(Sm2 sm2, Placement placement, Learner learner, Recommendation recommendation) {

    /** Review schedule of a word. Quality is on the 0-5 SM-2 scale. */
    public record Sm2(
            double initialEasiness,
            double minEasiness,
            int maxQuality,
            int rememberedQuality,
            int firstIntervalDays,
            int secondIntervalDays,
            int masteredRepetitions,
            int masteredMinQuality,
            Map<String, Integer> qualityByRating,
            Map<Integer, Integer> qualityByCorrectAnswersInRound) {
    }

    /** Adaptive placement and final test (CAT). */
    public record Placement(
            List<Skill> skillOrder,
            List<CefrLevel> levels,
            CefrLevel startLevel,
            int placementQuestions,
            int finalTestQuestions) {
    }

    /** Mastery update: {@code mastery += alpha * reliability * (score - mastery)}. */
    public record Learner(
            double alpha,
            double recentScoreWeight,
            double placementConfidence,
            double finalTestConfidence,
            Map<String, Double> reliabilityBySource) {
    }

    /** Daily plan: each candidate is scored by the weighted sum of its five factors. */
    public record Recommendation(
            String rulesVersion,
            int defaultBudgetMinutes,
            int weakPhonemeThreshold,
            int assignmentHorizonDays,
            int maxWeakPhonemes,
            int recentPracticeMinutes,
            int refreshAfterMinutes,
            int maxOverdueAssignments,
            int classSyllabusWords,
            Weights weights) {
    }

    public record Weights(double dueUrgency, double weakness, double roadmap, double goal, double freshness) {
    }
}
