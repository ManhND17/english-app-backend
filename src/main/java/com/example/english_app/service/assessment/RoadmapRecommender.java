package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Suggested next roadmap after a final test (spec §6.1): level up when the overall CEFR went up (or there is no
 * placement to compare with), hold the level when it stayed, review at the new level when it went down. The focus
 * skills are the weaknesses first, then the skills the student chose in the goal survey.
 */
public final class RoadmapRecommender {

    public enum Rule { LEVEL_UP, HOLD, REVIEW }

    public record Recommendation(
            Rule rule,
            CefrLevel currentCefr,
            CefrLevel targetCefr,
            List<LearnerSkill> focusSkills,
            Integer dailyStudyMinutes) {
    }

    private RoadmapRecommender() {
    }

    public static Recommendation recommend(
            CefrLevel cefrBefore,
            CefrLevel cefrAfter,
            List<LearnerSkill> weaknesses,
            List<LearnerSkill> surveyFocusSkills,
            Integer dailyStudyMinutes) {
        Rule rule = cefrBefore == null || cefrAfter.ordinal() > cefrBefore.ordinal() ? Rule.LEVEL_UP
                : cefrAfter == cefrBefore ? Rule.HOLD
                : Rule.REVIEW;
        CefrLevel target = rule == Rule.LEVEL_UP ? nextLevel(cefrAfter) : cefrAfter;

        Set<LearnerSkill> focus = new LinkedHashSet<>(weaknesses);
        if (surveyFocusSkills != null) {
            focus.addAll(surveyFocusSkills);
        }
        return new Recommendation(rule, cefrAfter, target, List.copyOf(focus), dailyStudyMinutes);
    }

    private static CefrLevel nextLevel(CefrLevel level) {
        CefrLevel[] levels = CefrLevel.values();
        return levels[Math.min(level.ordinal() + 1, levels.length - 1)];
    }
}
