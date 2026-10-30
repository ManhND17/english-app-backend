package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;

import java.util.Map;
import java.util.Set;

/**
 * Extra inputs for a roadmap made after a final test (spec §6.3). {@link #NONE} keeps the placement behaviour:
 * target one level up, every skill module at the overall level, any published exercise.
 *
 * @param targetCefr       the level the student chose to aim for; null = one level above the start
 * @param skillLevels      CEFR per skill from the final test; a skill below the overall level gets modules at its own level
 * @param doneExerciseIds  skill exercises the student already submitted (all versions); picked again only when nothing else is left
 */
public record RoadmapOptions(CefrLevel targetCefr, Map<LearnerSkill, CefrLevel> skillLevels, Set<Long> doneExerciseIds) {

    public static final RoadmapOptions NONE = new RoadmapOptions(null, Map.of(), Set.of());

    /** Level for one skill's modules: its own level when lower than the roadmap's, otherwise the roadmap's. */
    public CefrLevel levelFor(LearnerSkill skill, CefrLevel overall) {
        CefrLevel own = skillLevels.get(skill);
        return own != null && own.ordinal() < overall.ordinal() ? own : overall;
    }
}
