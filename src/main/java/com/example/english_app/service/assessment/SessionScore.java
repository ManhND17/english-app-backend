package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;

import java.util.Map;

/**
 * Result of a scored test session (placement CAT): evidence-bounded CEFR per skill, overall CEFR (median) and the
 * 0–100 score per skill. Passed from the final test (FinalTestService) to the report (FinalAssessmentService).
 */
public record SessionScore(CefrLevel overall, Map<Skill, CefrLevel> skillCefrs, SkillScores scores,
                           Map<Skill, CatScoreCalculator.AbilityEstimate> abilities, String modelVersion) {

    /** A staircase result: no Bayesian abilities. */
    public SessionScore(CefrLevel overall, Map<Skill, CefrLevel> skillCefrs, SkillScores scores) {
        this(overall, skillCefrs, scores, Map.of(), null);
    }

    public CatScoreCalculator.AbilityEstimate ability(Skill skill) {
        return abilities == null ? null : abilities.get(skill);
    }

    public short score(Skill skill) {
        return switch (skill) {
            case VOCABULARY -> scores.getVocab();
            case GRAMMAR -> scores.getGrammar();
            case READING -> scores.getReading();
            case LISTENING -> scores.getListening();
            case PRONUNCIATION -> scores.getPronunciation();
        };
    }
}
