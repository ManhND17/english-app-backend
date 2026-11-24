package com.example.english_app.repository.admin;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.PracticeSkill;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Learning outcomes for the admin dashboard. Scores are 0-100. Time ranges are half-open [from, to) in business
 * wall-clock time; snapshots cover learners who are not deleted.
 */
@Repository
@RequiredArgsConstructor
public class AdminLearningStore {

    public record SkillActivity(LearnerSkill skill, long events, long learners, Integer averageScore) {
    }

    public record TypeActivity(LearningEventType type, long events, long learners) {
    }

    public record SkillMastery(LearnerSkill skill, long learners, Integer averageMastery, long improving,
                               long declining) {
    }

    /** Either level may be null: placed but no profile yet, or a profile without a placement. */
    public record LevelPair(CefrLevel placement, CefrLevel current, long learners) {
    }

    /** Over each learner's latest roadmap. */
    public record RoadmapNow(long learners, Integer averageCompletion, long finished) {
    }

    public record RoadmapPeriod(long modulesCompleted, long learners, long roadmapsCompleted) {
    }

    public record SpeakingTotals(long started, long completed, long evaluationFailed, long cancelled, long inProgress,
                                 Integer averageFluency, Integer averageIntonation, Integer averageTaskCompletion) {
    }

    public record ExerciseTotals(long published, long neverAttempted, long attempts, long learners,
                                 Integer averageScore) {
    }

    public record ExerciseScore(long exerciseId, String title, PracticeSkill skill, CefrLevel level, long attempts,
                                Integer averageScore) {
    }

    private static final String SUBMITTED_IN_RANGE =
            "a.status = 'SUBMITTED' AND a.submitted_at >= :from AND a.submitted_at < :to";

    private final NamedParameterJdbcTemplate jdbc;

    public List<SkillActivity> skillActivity(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT skill, COUNT(*) AS events, COUNT(DISTINCT student_id) AS learners, ROUND(AVG(score)) AS score
                FROM learning_events
                WHERE occurred_at >= :from AND occurred_at < :to AND skill IS NOT NULL
                GROUP BY skill
                """, range(from, to),
                (rs, i) -> new SkillActivity(LearnerSkill.valueOf(rs.getString("skill")), rs.getLong("events"),
                        rs.getLong("learners"), integer(rs, "score")));
    }

    public List<TypeActivity> typeActivity(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT event_type, COUNT(*) AS events, COUNT(DISTINCT student_id) AS learners
                FROM learning_events
                WHERE occurred_at >= :from AND occurred_at < :to
                GROUP BY event_type ORDER BY events DESC, event_type
                """, range(from, to),
                (rs, i) -> new TypeActivity(LearningEventType.valueOf(rs.getString("event_type")),
                        rs.getLong("events"), rs.getLong("learners")));
    }

    public List<SkillMastery> skillMastery() {
        return jdbc.query("""
                SELECT s.skill, COUNT(*) AS learners, ROUND(AVG(s.mastery)) AS mastery,
                       COUNT(*) FILTER (WHERE s.trend = 'UP') AS improving,
                       COUNT(*) FILTER (WHERE s.trend = 'DOWN') AS declining
                FROM learner_skill_states s JOIN users u ON u.id = s.student_id
                WHERE u.deleted_at IS NULL AND s.mastery IS NOT NULL
                GROUP BY s.skill
                """, new MapSqlParameterSource(),
                (rs, i) -> new SkillMastery(LearnerSkill.valueOf(rs.getString("skill")), rs.getLong("learners"),
                        integer(rs, "mastery"), rs.getLong("improving"), rs.getLong("declining")));
    }

    public List<LevelPair> levelPairs() {
        return jdbc.query("""
                SELECT o.placement_cefr_level AS placement, p.cefr_level AS current, COUNT(*) AS learners
                FROM users u
                LEFT JOIN student_onboarding o ON o.student_id = u.id
                LEFT JOIN learner_profiles p ON p.student_id = u.id
                WHERE u.role = 'STUDENT' AND u.deleted_at IS NULL
                  AND (o.placement_cefr_level IS NOT NULL OR p.cefr_level IS NOT NULL)
                GROUP BY 1, 2
                """, new MapSqlParameterSource(),
                (rs, i) -> new LevelPair(level(rs, "placement"), level(rs, "current"), rs.getLong("learners")));
    }

    public RoadmapNow roadmapNow() {
        return jdbc.queryForObject("""
                WITH latest AS (
                    SELECT student_id, MAX(roadmap_version) AS version FROM roadmap_module_progress GROUP BY student_id),
                per_learner AS (
                    SELECT p.student_id, COUNT(*) AS total, COUNT(*) FILTER (WHERE p.status = 'COMPLETED') AS done
                    FROM roadmap_module_progress p
                    JOIN latest l ON l.student_id = p.student_id AND l.version = p.roadmap_version
                    JOIN users u ON u.id = p.student_id AND u.deleted_at IS NULL
                    GROUP BY p.student_id)
                SELECT COUNT(*) AS learners, ROUND(AVG(done * 100.0 / NULLIF(total, 0))) AS completion,
                       COUNT(*) FILTER (WHERE total > 0 AND done = total) AS finished
                FROM per_learner
                """, new MapSqlParameterSource(),
                (rs, i) -> new RoadmapNow(rs.getLong("learners"), integer(rs, "completion"), rs.getLong("finished")));
    }

    public RoadmapPeriod roadmapPeriod(LocalDateTime from, LocalDateTime to) {
        return jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM roadmap_module_progress
                        WHERE completed_at >= :from AND completed_at < :to) AS modules,
                       (SELECT COUNT(DISTINCT student_id) FROM roadmap_module_progress
                        WHERE completed_at >= :from AND completed_at < :to) AS learners,
                       (SELECT COUNT(DISTINCT student_id) FROM learning_events
                        WHERE event_type = 'ROADMAP_COMPLETED' AND occurred_at >= :from AND occurred_at < :to)
                           AS roadmaps
                """, range(from, to),
                (rs, i) -> new RoadmapPeriod(rs.getLong("modules"), rs.getLong("learners"), rs.getLong("roadmaps")));
    }

    /** Sessions started in the range; scores average the COMPLETED ones only. */
    public SpeakingTotals speaking(LocalDateTime from, LocalDateTime to) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS started,
                       COUNT(*) FILTER (WHERE status = 'COMPLETED') AS completed,
                       COUNT(*) FILTER (WHERE status = 'EVALUATION_FAILED') AS evaluation_failed,
                       COUNT(*) FILTER (WHERE status = 'CANCELLED') AS cancelled,
                       COUNT(*) FILTER (WHERE status IN ('ONGOING', 'EVALUATING')) AS in_progress,
                       ROUND(AVG(fluency_score) FILTER (WHERE status = 'COMPLETED')) AS fluency,
                       ROUND(AVG(intonation_score) FILTER (WHERE status = 'COMPLETED')) AS intonation,
                       ROUND(AVG(task_completion_score) FILTER (WHERE status = 'COMPLETED')) AS task_completion
                FROM speaking_sessions
                WHERE started_at >= :from AND started_at < :to
                """, range(from, to),
                (rs, i) -> new SpeakingTotals(rs.getLong("started"), rs.getLong("completed"),
                        rs.getLong("evaluation_failed"), rs.getLong("cancelled"), rs.getLong("in_progress"),
                        integer(rs, "fluency"), integer(rs, "intonation"), integer(rs, "task_completion")));
    }

    /** published and neverAttempted are current; attempts, learners and score cover the range. */
    public ExerciseTotals exercises(LocalDateTime from, LocalDateTime to) {
        return jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM skill_exercises WHERE status = 'PUBLISHED') AS published,
                       (SELECT COUNT(*) FROM skill_exercises e WHERE e.status = 'PUBLISHED' AND NOT EXISTS (
                            SELECT 1 FROM skill_exercise_attempts a
                            WHERE a.exercise_id = e.id AND a.status = 'SUBMITTED')) AS never_attempted,
                       COUNT(a.id) AS attempts, COUNT(DISTINCT a.student_id) AS learners,
                       ROUND(AVG(a.score)) AS score
                FROM skill_exercise_attempts a
                WHERE %s
                """.formatted(SUBMITTED_IN_RANGE), range(from, to),
                (rs, i) -> new ExerciseTotals(rs.getLong("published"), rs.getLong("never_attempted"),
                        rs.getLong("attempts"), rs.getLong("learners"), integer(rs, "score")));
    }

    /** Published exercises with at least {@code minAttempts} attempts in the range averaging below {@code below}. */
    public List<ExerciseScore> lowScoringExercises(LocalDateTime from, LocalDateTime to, int minAttempts, int below,
                                                   int limit) {
        return exerciseScores("""
                HAVING COUNT(*) >= :minAttempts AND AVG(a.score) < :below
                ORDER BY AVG(a.score), COUNT(*) DESC, e.id
                """, range(from, to).addValue("minAttempts", minAttempts).addValue("below", below)
                .addValue("limit", limit));
    }

    public List<ExerciseScore> mostAttemptedExercises(LocalDateTime from, LocalDateTime to, int limit) {
        return exerciseScores("ORDER BY COUNT(*) DESC, e.id", range(from, to).addValue("limit", limit));
    }

    /** {@code tail} is one of the two constant clauses above, never input. */
    private List<ExerciseScore> exerciseScores(String tail, MapSqlParameterSource params) {
        return jdbc.query("""
                SELECT e.id, e.title, e.skill, e.cefr_level, COUNT(*) AS attempts, ROUND(AVG(a.score)) AS score
                FROM skill_exercise_attempts a JOIN skill_exercises e ON e.id = a.exercise_id
                WHERE e.status = 'PUBLISHED' AND %s
                GROUP BY e.id, e.title, e.skill, e.cefr_level
                %s
                LIMIT :limit
                """.formatted(SUBMITTED_IN_RANGE, tail), params,
                (rs, i) -> new ExerciseScore(rs.getLong("id"), rs.getString("title"),
                        PracticeSkill.valueOf(rs.getString("skill")), CefrLevel.valueOf(rs.getString("cefr_level")),
                        rs.getLong("attempts"), integer(rs, "score")));
    }

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        BigDecimal value = rs.getBigDecimal(column);
        return value == null ? null : value.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private static CefrLevel level(ResultSet rs, String column) throws SQLException {
        String value = rs.getString(column);
        return value == null ? null : CefrLevel.valueOf(value);
    }

    private static MapSqlParameterSource range(LocalDateTime from, LocalDateTime to) {
        return new MapSqlParameterSource().addValue("from", from).addValue("to", to);
    }
}
