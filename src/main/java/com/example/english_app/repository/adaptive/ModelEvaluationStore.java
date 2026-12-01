package com.example.english_app.repository.adaptive;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Learning history read back to check the v2 models against what learners really did (adaptive v2 §2.6, §3.5). */
@Repository
@RequiredArgsConstructor
public class ModelEvaluationStore {

    /** One graded practice answer; levels are CEFR ordinals, null when unknown. */
    public record EloAnswer(long studentId, long itemId, String skill, String grammarCode, Integer itemLevel,
                            Integer learnerLevel, boolean correct, LocalDateTime at) {
    }

    public record SkillScore(long studentId, String skill, double score, LocalDateTime at) {
    }

    /** Words rated {@code rating} and reviewed again later: how many were remembered at that next review. */
    public record RatingOutcome(String rating, long reviews, long recalledNext, Double predictedRecall,
                                Double averageGapDays) {
    }

    /** Reviews whose predicted recall fell in [fromPct, toPct): how many were really remembered. */
    public record RecallBin(int fromPct, int toPct, long reviews, Double predictedRecall, long remembered) {
    }

    private static final String LEVEL = """
            CASE %s WHEN 'A1' THEN 0 WHEN 'A2' THEN 1 WHEN 'B1' THEN 2 WHEN 'B2' THEN 3
                    WHEN 'C1' THEN 4 WHEN 'C2' THEN 5 END""";

    private final NamedParameterJdbcTemplate jdbc;

    /** The latest {@code limit} graded answers in [from, to), oldest first. */
    public List<EloAnswer> eloAnswers(LocalDateTime from, LocalDateTime to, int limit) {
        List<EloAnswer> rows = new ArrayList<>(jdbc.query("""
                SELECT t.student_id, a.item_id, e.skill, g.code AS grammar_code,
                       %s AS item_level, %s AS learner_level, a.is_correct, t.submitted_at
                FROM skill_exercise_attempt_answers a
                JOIN skill_exercise_attempts t ON t.id = a.attempt_id
                JOIN skill_exercise_items i ON i.id = a.item_id
                JOIN skill_exercises e ON e.id = i.exercise_id
                LEFT JOIN grammar_points g ON g.id = e.grammar_point_id
                LEFT JOIN learner_skill_states ls ON ls.student_id = t.student_id AND ls.skill = e.skill
                WHERE t.submitted_at >= :from AND t.submitted_at < :to
                ORDER BY t.submitted_at DESC, a.attempt_id DESC, a.item_id DESC
                LIMIT :limit
                """.formatted(LEVEL.formatted("e.cefr_level"), LEVEL.formatted("ls.cefr_level")),
                range(from, to).addValue("limit", limit),
                (rs, i) -> new EloAnswer(rs.getLong("student_id"), rs.getLong("item_id"), rs.getString("skill"),
                        rs.getString("grammar_code"), (Integer) rs.getObject("item_level"),
                        (Integer) rs.getObject("learner_level"), rs.getBoolean("is_correct"),
                        rs.getTimestamp("submitted_at").toLocalDateTime())));
        Collections.reverse(rows);
        return rows;
    }

    /** The latest {@code limit} pronunciation and speaking scores in [from, to), oldest first. */
    public List<SkillScore> skillScores(LocalDateTime from, LocalDateTime to, int limit) {
        List<SkillScore> rows = new ArrayList<>(jdbc.query("""
                SELECT student_id, skill, score, occurred_at
                FROM learning_events
                WHERE event_type IN ('PRONUNCIATION_PRACTICED', 'SPEAKING_SESSION_EVALUATED')
                  AND skill IN ('PRONUNCIATION', 'SPEAKING') AND score IS NOT NULL
                  AND occurred_at >= :from AND occurred_at < :to
                ORDER BY occurred_at DESC, seq DESC
                LIMIT :limit
                """, range(from, to).addValue("limit", limit),
                (rs, i) -> new SkillScore(rs.getLong("student_id"), rs.getString("skill"), rs.getDouble("score"),
                        rs.getTimestamp("occurred_at").toLocalDateTime())));
        Collections.reverse(rows);
        return rows;
    }

    /** The next review is looked up over all history, so a word rated in range counts even if reviewed after it. */
    public List<RatingOutcome> ratingOutcomes(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT w.rating, COUNT(*) AS reviews,
                       SUM(CASE WHEN w.next_rating <> 'AGAIN' THEN 1 ELSE 0 END) AS recalled_next,
                       AVG(w.next_recall) AS predicted_recall,
                       AVG(EXTRACT(EPOCH FROM (w.next_at - w.completed_at)) / 86400.0) AS average_gap_days
                FROM (SELECT rw.rating, rw.completed_at,
                             LEAD(rw.rating) OVER next_review AS next_rating,
                             LEAD(rw.recall_before) OVER next_review AS next_recall,
                             LEAD(rw.completed_at) OVER next_review AS next_at
                      FROM vocabulary_review_words rw
                      JOIN vocabulary_review_sessions s ON s.id = rw.session_id
                      WHERE rw.completed_at IS NOT NULL AND rw.rating IS NOT NULL
                      WINDOW next_review AS (PARTITION BY s.student_id, rw.vocabulary_id
                                             ORDER BY rw.completed_at, rw.id)) w
                WHERE w.next_rating IS NOT NULL AND w.completed_at >= :from AND w.completed_at < :to
                GROUP BY w.rating
                """, range(from, to),
                (rs, i) -> new RatingOutcome(rs.getString("rating"), rs.getLong("reviews"),
                        rs.getLong("recalled_next"), nullableDouble(rs.getObject("predicted_recall")),
                        nullableDouble(rs.getObject("average_gap_days"))));
    }

    /** Words already in review (not first contacts), by the recall FSRS predicted when the session started. */
    public List<RecallBin> recallBins(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT b.from_pct, b.to_pct, COUNT(*) AS reviews, AVG(b.recall_before) AS predicted_recall,
                       SUM(CASE WHEN b.rating <> 'AGAIN' THEN 1 ELSE 0 END) AS remembered
                FROM (SELECT recall_before, rating,
                             CASE WHEN recall_before < 0.5 THEN 0 WHEN recall_before < 0.7 THEN 50
                                  WHEN recall_before < 0.8 THEN 70 WHEN recall_before < 0.9 THEN 80 ELSE 90 END AS from_pct,
                             CASE WHEN recall_before < 0.5 THEN 50 WHEN recall_before < 0.7 THEN 70
                                  WHEN recall_before < 0.8 THEN 80 WHEN recall_before < 0.9 THEN 90 ELSE 100 END AS to_pct
                      FROM vocabulary_review_words
                      WHERE completed_at >= :from AND completed_at < :to AND rating IS NOT NULL
                        AND recall_before IS NOT NULL AND status_before <> 'NEW') b
                GROUP BY b.from_pct, b.to_pct
                ORDER BY b.from_pct
                """, range(from, to),
                (rs, i) -> new RecallBin(rs.getInt("from_pct"), rs.getInt("to_pct"), rs.getLong("reviews"),
                        nullableDouble(rs.getObject("predicted_recall")), rs.getLong("remembered")));
    }

    /** Recommendations by activity type; {@code type} null is the total. */
    public record RecommendationOutcome(String type, long shown, long started, long completed,
                                        Double averageReward, Double averageGain) {
    }

    /** Recommendations by predicted chance of a right answer, in tenths ({@code bucket} 0-9). */
    public record FitOutcome(int bucket, long shown, long completed, Double averageGain) {
    }

    private static final String OUTCOME_COLUMNS = """
            COUNT(*) AS shown, COUNT(started_at) AS started, COUNT(completed_at) AS completed,
            AVG(COALESCE(reward, CASE WHEN shown_at < :today THEN 0 END)) AS average_reward,
            AVG(CASE WHEN completed_at IS NOT NULL THEN mastery_after - mastery_before END) AS average_gain
            """;

    /** Per type, then one total row; an item shown before {@code today} and never completed counts reward 0. */
    public List<RecommendationOutcome> recommendationOutcomes(LocalDateTime from, LocalDateTime to,
                                                              LocalDateTime today) {
        MapSqlParameterSource params = range(from, to).addValue("today", today);
        List<RecommendationOutcome> rows = new ArrayList<>(jdbc.query(
                "SELECT type, " + OUTCOME_COLUMNS + " FROM recommendation_events "
                        + "WHERE shown_at >= :from AND shown_at < :to GROUP BY type ORDER BY type",
                params, (rs, i) -> outcome(rs.getString("type"), rs)));
        rows.addAll(jdbc.query("SELECT " + OUTCOME_COLUMNS + " FROM recommendation_events "
                        + "WHERE shown_at >= :from AND shown_at < :to",
                params, (rs, i) -> outcome(null, rs)));
        return rows;
    }

    public List<FitOutcome> fitOutcomes(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT LEAST(9, FLOOR(CAST(features ->> 'predictedCorrect' AS numeric) * 10)) AS bucket,
                       COUNT(*) AS shown, COUNT(completed_at) AS completed,
                       AVG(CASE WHEN completed_at IS NOT NULL THEN mastery_after - mastery_before END) AS average_gain
                FROM recommendation_events
                WHERE shown_at >= :from AND shown_at < :to AND features ->> 'predictedCorrect' IS NOT NULL
                GROUP BY 1
                ORDER BY 1
                """, range(from, to),
                (rs, i) -> new FitOutcome(rs.getInt("bucket"), rs.getLong("shown"), rs.getLong("completed"),
                        nullableDouble(rs.getObject("average_gain"))));
    }

    private static RecommendationOutcome outcome(String type, ResultSet rs) throws SQLException {
        return new RecommendationOutcome(type, rs.getLong("shown"), rs.getLong("started"), rs.getLong("completed"),
                nullableDouble(rs.getObject("average_reward")), nullableDouble(rs.getObject("average_gain")));
    }

    private static MapSqlParameterSource range(LocalDateTime from, LocalDateTime to) {
        return new MapSqlParameterSource().addValue("from", from).addValue("to", to);
    }

    private static Double nullableDouble(Object value) {
        return value == null ? null : ((Number) value).doubleValue();
    }
}
