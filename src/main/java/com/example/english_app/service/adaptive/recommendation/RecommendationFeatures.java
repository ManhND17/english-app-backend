package com.example.english_app.service.adaptive.recommendation;

/**
 * What the score of a candidate is computed from (adaptive v2 §4.2).
 *
 * @param need               knowledge gap left, 0–1, already pulled towards the population when evidence is thin
 * @param confidence         how much of {@code need} comes from the learner's own answers, 0–1
 * @param predictedCorrect   probability of answering right (Elo, or FSRS recall for words); null when unknown
 * @param hoursSincePractice hours since the same knowledge component was practised; null when spacing does not apply
 * @param goal               the skill is one of the learner's goals
 * @param roadmap            the activity belongs to this week of the roadmap
 * @param hoursToDeadline    hours left before an assignment is due; null when there is no deadline
 */
public record RecommendationFeatures(double need, double confidence, Double predictedCorrect,
                                     Double hoursSincePractice, boolean goal, boolean roadmap,
                                     Double hoursToDeadline) {
}
