package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.service.onboarding.PlacementResultFactory;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CatScoreCalculator {

    public static final Skill[] SKILL_BLUEPRINT = {
            Skill.VOCABULARY, Skill.GRAMMAR, Skill.READING, Skill.LISTENING, Skill.PRONUNCIATION
    };

    /** Every skill starts its estimate here; each correct answer moves it up one CEFR level, each wrong one down one. */
    public static final CefrLevel START_LEVEL = CefrLevel.A2;

    private final PlacementResultFactory resultFactory;

    public Skill getTargetSkill(int answeredCount) {
        return SKILL_BLUEPRINT[answeredCount % SKILL_BLUEPRINT.length];
    }

    public CefrLevel getSkillEstimate(PlacementTestSession session, Skill skill) {
        CefrLevel estimate = switch (skill) {
            case VOCABULARY -> session.getVocabCefrEstimate();
            case GRAMMAR -> session.getGrammarCefrEstimate();
            case READING -> session.getReadingCefrEstimate();
            case LISTENING -> session.getListeningCefrEstimate();
            case PRONUNCIATION -> session.getPronunciationCefrEstimate();
        };
        return estimate != null ? estimate : START_LEVEL;
    }

    public void setSkillEstimate(PlacementTestSession session, Skill skill, CefrLevel level) {
        switch (skill) {
            case VOCABULARY -> session.setVocabCefrEstimate(level);
            case GRAMMAR -> session.setGrammarCefrEstimate(level);
            case READING -> session.setReadingCefrEstimate(level);
            case LISTENING -> session.setListeningCefrEstimate(level);
            case PRONUNCIATION -> session.setPronunciationCefrEstimate(level);
        }
    }

    public Map<Skill, CefrLevel> getAllSkillEstimates(PlacementTestSession session) {
        Map<Skill, CefrLevel> estimates = new EnumMap<>(Skill.class);
        for (Skill skill : SKILL_BLUEPRINT) {
            estimates.put(skill, getSkillEstimate(session, skill));
        }
        return estimates;
    }

    public void updateSkillCatState(
            PlacementTestSession session,
            Skill skill,
            boolean isCorrect,
            int questionLimit) {
        CefrLevel[] levels = CefrLevel.values();
        int idx = getSkillEstimate(session, skill).ordinal();

        if (isCorrect) {
            if (idx < levels.length - 1) {
                setSkillEstimate(session, skill, levels[idx + 1]);
            }
            session.setCurrentWrongStreak(0);
        } else {
            if (idx > 0) {
                setSkillEstimate(session, skill, levels[idx - 1]);
            }
            session.setCurrentWrongStreak(session.getCurrentWrongStreak() + 1);
        }

        double progress = (session.getCurrentQuestionIndex() / (double) questionLimit) * 100.0;
        session.setProgressPercent(BigDecimal.valueOf(Math.min(progress, 100.0)));
    }

    public SessionScore scoreSession(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        SkillScores scores = resultFactory.calculateAllSkills(answers);
        // Bound each estimate by the hardest level the learner actually saw so an A2->C1 streak cannot report C2.
        Map<Skill, CefrLevel> skillCefrs = getEvidenceBoundedSkillEstimates(session, answers);
        CefrLevel overall = resultFactory.calculateFinalCefrMedian(skillCefrs);
        return new SessionScore(overall, skillCefrs, scores);
    }

    public boolean isLegacySession(PlacementTestSession session) {
        return session.getVocabCefrEstimate() == null
                && session.getGrammarCefrEstimate() == null
                && session.getReadingCefrEstimate() == null
                && session.getListeningCefrEstimate() == null
                && session.getPronunciationCefrEstimate() == null;
    }

    private Map<Skill, CefrLevel> getEvidenceBoundedSkillEstimates(
            PlacementTestSession session,
            List<PlacementTestAnswer> answers) {
        Map<Skill, CefrLevel> estimates = getAllSkillEstimates(session);
        Map<Skill, CefrLevel> hardestSeen = new EnumMap<>(Skill.class);
        for (PlacementTestAnswer answer : answers) {
            if (answer.getQuestion() == null
                    || answer.getQuestion().getSkill() == null
                    || answer.getQuestion().getCefrLevel() == null) {
                continue;
            }
            hardestSeen.merge(
                    answer.getQuestion().getSkill(),
                    answer.getQuestion().getCefrLevel(),
                    (left, right) -> left.ordinal() >= right.ordinal() ? left : right);
        }
        for (Skill skill : SKILL_BLUEPRINT) {
            CefrLevel evidenceCeiling = hardestSeen.get(skill);
            CefrLevel estimate = estimates.get(skill);
            if (evidenceCeiling != null && estimate.ordinal() > evidenceCeiling.ordinal()) {
                estimates.put(skill, evidenceCeiling);
            }
        }
        return estimates;
    }
}

