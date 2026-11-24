package com.example.english_app.dto.response.admin;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.PracticeSkill;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Learning outcomes and content quality. Scores and mastery are 0-100. Activity, roadmap modules, speaking and
 * exercise attempts cover [from, to]; skill mastery, levels and the roadmap's current completion are as of now.
 *
 * @param skills     every skill, in the enum's order
 * @param activities only the event types that happened, most frequent first
 */
public record AdminLearningResponse(
        LocalDate from,
        LocalDate to,
        List<SkillStats> skills,
        List<ActivityStats> activities,
        Levels levels,
        Roadmap roadmap,
        Speaking speaking,
        Exercises exercises) {

    /**
     * @param averageScore   of the scored events in the range; null when none
     * @param averageMastery current mastery of the learners who have one for this skill
     * @param improving      learners whose mastery trend is UP
     */
    public record SkillStats(LearnerSkill skill, long events, long learners, Integer averageScore,
                             long masteryLearners, Integer averageMastery, long improving, long declining) {
    }

    public record ActivityStats(LearningEventType type, long events, long learners) {
    }

    /**
     * @param placement level given by the placement test (every level present, 0 if none)
     * @param current   level the learner model holds now (every level present, 0 if none)
     * @param compared  learners with both levels; movedUp + unchanged + movedDown = compared
     */
    public record Levels(Map<CefrLevel, Long> placement, Map<CefrLevel, Long> current, long compared,
                         long movedUp, long unchanged, long movedDown) {
    }

    /**
     * @param learners          learners with a roadmap
     * @param averageCompletion mean % of modules completed in each learner's latest roadmap
     * @param finished          learners whose latest roadmap is fully completed
     * @param roadmapsCompleted learners who completed a roadmap in the range
     */
    public record Roadmap(long learners, Integer averageCompletion, long finished, long modulesCompleted,
                          long learnersCompletingModules, long roadmapsCompleted) {
    }

    /** Sessions started in the range; averages are over the COMPLETED ones. */
    public record Speaking(long started, long completed, long evaluationFailed, long cancelled, long inProgress,
                           Integer averageFluency, Integer averageIntonation, Integer averageTaskCompletion) {
    }

    /**
     * @param published      published exercises now
     * @param neverAttempted published exercises nobody has ever submitted
     * @param lowScoring     averaging below {@code lowScoreThreshold} with at least {@code minAttempts} attempts in
     *                       the range, lowest first
     */
    public record Exercises(long published, long neverAttempted, long attempts, long learners, Integer averageScore,
                            int lowScoreThreshold, int minAttempts, List<ExerciseScore> lowScoring,
                            List<ExerciseScore> mostAttempted) {
    }

    public record ExerciseScore(long exerciseId, String title, PracticeSkill skill, CefrLevel level, long attempts,
                                Integer averageScore) {
    }
}
