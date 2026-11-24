package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.enums.LearnerSkill;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

final class CandidateSupport {

    /** Mastery assumed for the population when no learner has data yet. */
    private static final double NEUTRAL_MASTERY = 50;

    private CandidateSupport() {
    }

    static Optional<LearnerSkillState> state(TodayPlanContext context, LearnerSkill skill) {
        return context.skillStates().stream().filter(state -> state.getSkill() == skill).findFirst();
    }

    /** The learner's gap in a skill (1 − mastery), pulled towards the population as much as evidence is thin. */
    static RecommendationFeatures skillNeed(TodayPlanContext context, LearnerSkill skill, boolean roadmap,
                                            Double hoursSincePractice, Double hoursToDeadline) {
        Optional<LearnerSkillState> state = state(context, skill);
        double confidence = state.map(LearnerSkillState::getConfidence).map(value -> value.doubleValue()).orElse(0.0);
        double need = state.map(LearnerSkillState::getMastery).map(value -> 1 - value.doubleValue() / 100)
                .orElse(populationNeed(context, skill));
        return new RecommendationFeatures(shrink(context, skill, need, confidence), confidence, null,
                hoursSincePractice, goalFocus(context, skill), roadmap, hoursToDeadline);
    }

    /** need = c × learner's need + (1 − c) × population's need (adaptive v2 §4.2). */
    static double shrink(TodayPlanContext context, LearnerSkill skill, double need, double confidence) {
        double c = Math.min(1, Math.max(0, confidence));
        return c * need + (1 - c) * populationNeed(context, skill);
    }

    static double populationNeed(TodayPlanContext context, LearnerSkill skill) {
        Double mastery = context.populationMastery() == null ? null : context.populationMastery().get(skill);
        return 1 - (mastery == null ? NEUTRAL_MASTERY : mastery) / 100;
    }

    /** Hours since the skill was last practised; null when never. */
    static Double hoursSinceSkillPractice(TodayPlanContext context, LearnerSkill skill) {
        return state(context, skill).map(LearnerSkillState::getLastPracticedAt)
                .map(last -> hoursBetween(last, context.now())).orElse(null);
    }

    static Double hoursBetween(LocalDateTime from, LocalDateTime to) {
        return from == null ? null : Math.max(0, Duration.between(from, to).toMinutes() / 60.0);
    }

    static boolean goalFocus(TodayPlanContext context, LearnerSkill skill) {
        return context.survey() != null && context.survey().focusSkills().contains(skill);
    }

    static long percent(double share) {
        return Math.round(share * 100);
    }
}
