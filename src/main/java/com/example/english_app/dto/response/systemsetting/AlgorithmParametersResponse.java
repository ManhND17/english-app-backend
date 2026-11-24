package com.example.english_app.dto.response.systemsetting;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;

import java.util.List;
import java.util.Map;

/**
 * Read-only view of the learning algorithms' parameters, taken from the values the code actually uses. They are
 * calibrated, so they are shown to admins but deliberately cannot be edited here.
 */
public record AlgorithmParametersResponse(Fsrs fsrs, VocabularyReview vocabularyReview, Placement placement,
                                          Learner learner, Recommendation recommendation) {

    /** FSRS-5 memory model of a word: grades 1 Again, 2 Hard, 3 Good, 4 Easy. */
    public record Fsrs(
            double desiredRetention,
            int maximumIntervalDays,
            List<Double> weights,
            Map<String, Integer> gradeByRating) {
    }

    /** Server-graded vocabulary review and word levels (stabilities in days). */
    public record VocabularyReview(
            int sessionWords,
            double lowRecall,
            double highRecall,
            double slowFactor,
            double fastFactor,
            int learningStabilityDays,
            int masteredStabilityDays,
            int proficientStabilityDays,
            int masteredSpacingDays,
            int requiredTypedCorrect,
            int requiredUsageCorrect) {
    }

    /** Adaptive placement and final test (CAT). */
    public record Placement(
            List<Skill> skillOrder,
            List<CefrLevel> levels,
            CefrLevel startLevel,
            int placementQuestions,
            int finalTestQuestions) {
    }

    /**
     * Skill mastery: Elo for grammar, reading and listening (K = alpha / (1 + beta × answers)); FSRS recall for
     * vocabulary; Kalman filter for pronunciation and speaking.
     */
    public record Learner(
            double placementConfidence,
            double finalTestConfidence,
            double eloStudentAlpha,
            double eloStudentBeta,
            double eloItemAlpha,
            double eloItemBeta,
            List<Double> eloCefrAnchors,
            double kalmanInitialVariance,
            double kalmanProcessNoisePerDay,
            double kalmanPronunciationNoise,
            double kalmanSpeakingNoise) {
    }

    /**
     * Daily plan (adaptive v2 §4.2): value = need × fit(P) × effect × spacing × priority, ordered by value per
     * minute; fit(P) = exp(−(P − targetCorrect)² / (2 fitWidth²)).
     */
    public record Recommendation(
            String rulesVersion,
            String algorithmVersion,
            int defaultBudgetMinutes,
            int weakPhonemeThreshold,
            int assignmentHorizonDays,
            int maxWeakPhonemes,
            int recentPracticeMinutes,
            int refreshAfterMinutes,
            int maxOverdueAssignments,
            int classSyllabusWords,
            double targetCorrect,
            double fitWidth,
            double spacingHours,
            double deadlineHours,
            double diversityFactor,
            PriorityWeights priorityWeights,
            Map<String, Double> effect) {
    }

    /** Weights of the priority factor, relative to filling the learner's gap. */
    public record PriorityWeights(double goal, double roadmap, double deadline) {
    }
}
