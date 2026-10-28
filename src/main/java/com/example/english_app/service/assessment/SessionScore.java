package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;

import java.util.Map;

/**
 * Result of a scored test session (placement CAT): evidence-bounded CEFR per skill, overall CEFR (median) and the
 * 0–100 score per skill. Passed from the final test (FinalTestService) to the report (FinalAssessmentService).
 */
public record SessionScore(CefrLevel overall, Map<Skill, CefrLevel> skillCefrs, SkillScores scores) {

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
