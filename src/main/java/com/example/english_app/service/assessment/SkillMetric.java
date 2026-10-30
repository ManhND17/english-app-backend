package com.example.english_app.service.assessment;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;

/**
 * One skill row of an end-of-roadmap report (final_assessment_design.md §4.1).
 *
 * @param inTest        measured by the final test (false for SPEAKING, which comes from practice only)
 * @param cefrBefore    placement result; null when the placement test was skipped
 * @param practiceScore average practice score 0–100 during the roadmap; null without practice
 * @param evidence      number of practice attempts during the roadmap
 */
public record SkillMetric(
        LearnerSkill skill,
        boolean inTest,
        CefrLevel cefrBefore,
        CefrLevel cefrAfter,
        Integer scoreBefore,
        Integer scoreAfter,
        Integer practiceScore,
        int evidence) {

    /** CEFR steps gained since placement; null without a placement result. */
    public Integer levelGain() {
        return cefrBefore == null || cefrAfter == null ? null : cefrAfter.ordinal() - cefrBefore.ordinal();
    }
}
