package com.example.english_app.repository.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Learner engagement for the admin dashboard. A learner "studied" on a day when student_daily_activity has at least
 * one session (activity_count > 0); a day with only an XP award does not count. Day ranges are half-open [from, to).
 */
@Repository
@RequiredArgsConstructor
public class AdminEngagementStore {

    /** Distinct learners per window ending on the same day, and learner-days of the 30-day window. */
    public record ActiveWindows(long day, long week, long month, long monthLearnerDays) {
    }

    public record StudyTotals(long learners, long learnerDays, long seconds) {
    }

    public record Funnel(long signups, long placementDone, long placementSkipped, long onboarded, long studied,
                         long paid) {
    }

    public record CohortSize(LocalDate week, long learners) {
    }

    /** Learners of a sign-up week who studied during the {@code weekOffset}-th week after it (0 = that week). */
    public record CohortWeek(LocalDate week, int weekOffset, long learners) {
    }

    public record StreakBands(long none, long oneToTwo, long threeToSix, long oneToFourWeeks, long monthOrMore) {
    }

    private static final String STUDENTS_SIGNED_UP = """
            SELECT id, CAST(date_trunc('week', created_at) AS date) AS week FROM users
            WHERE role = 'STUDENT' AND created_at >= :from AND created_at < :to
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public ActiveWindows activeWindows(LocalDate day) {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT student_id) FILTER (WHERE activity_date = :day) AS day_learners,
                       COUNT(DISTINCT student_id) FILTER (WHERE activity_date >= :weekFrom) AS week_learners,
                       COUNT(DISTINCT student_id) AS month_learners,
                       COUNT(*) AS learner_days
                FROM student_daily_activity
                WHERE activity_date >= :monthFrom AND activity_date <= :day AND activity_count > 0
                """, new MapSqlParameterSource().addValue("day", day)
                        .addValue("weekFrom", day.minusDays(6)).addValue("monthFrom", day.minusDays(29)),
                (rs, i) -> new ActiveWindows(rs.getLong("day_learners"), rs.getLong("week_learners"),
                        rs.getLong("month_learners"), rs.getLong("learner_days")));
    }

    /** Learners who studied in [previousFrom, recentFrom) but not in [recentFrom, to]. */
    public long lapsedLearners(LocalDate previousFrom, LocalDate recentFrom, LocalDate to) {
        return count("""
                SELECT COUNT(*) FROM (
                    SELECT student_id FROM student_daily_activity
                    WHERE activity_date >= :previousFrom AND activity_date <= :to AND activity_count > 0
                    GROUP BY student_id
                    HAVING MAX(activity_date) < :recentFrom) lapsed
                """, new MapSqlParameterSource().addValue("previousFrom", previousFrom)
                .addValue("recentFrom", recentFrom).addValue("to", to));
    }

    public StudyTotals studyTotals(LocalDate from, LocalDate to) {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT student_id) AS learners, COUNT(*) AS learner_days,
                       COALESCE(SUM(measured_seconds + estimated_seconds), 0) AS seconds
                FROM student_daily_activity
                WHERE activity_date >= :from AND activity_date < :to AND activity_count > 0
                """, new MapSqlParameterSource().addValue("from", from).addValue("to", to),
                (rs, i) -> new StudyTotals(rs.getLong("learners"), rs.getLong("learner_days"), rs.getLong("seconds")));
    }

    /** Where the learners who signed up in [from, to) are now; "paid" means a production Google Play order. */
    public Funnel funnel(LocalDateTime from, LocalDateTime to) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS signups,
                       COUNT(*) FILTER (WHERE o.placement_completed_at IS NOT NULL) AS placement_done,
                       COUNT(*) FILTER (WHERE o.placement_completed_at IS NULL AND o.is_placement_skipped)
                           AS placement_skipped,
                       COUNT(*) FILTER (WHERE u.onboarding_completed) AS onboarded,
                       COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM student_daily_activity a
                           WHERE a.student_id = u.id AND a.activity_count > 0)) AS studied,
                       COUNT(*) FILTER (WHERE EXISTS (SELECT 1 FROM store_orders s
                           WHERE s.user_id = u.id AND s.environment = 'PRODUCTION')) AS paid
                FROM users u LEFT JOIN student_onboarding o ON o.student_id = u.id
                WHERE u.role = 'STUDENT' AND u.created_at >= :from AND u.created_at < :to
                """, new MapSqlParameterSource().addValue("from", from).addValue("to", to),
                (rs, i) -> new Funnel(rs.getLong("signups"), rs.getLong("placement_done"),
                        rs.getLong("placement_skipped"), rs.getLong("onboarded"), rs.getLong("studied"),
                        rs.getLong("paid")));
    }

    public List<CohortSize> cohortSizes(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("SELECT week, COUNT(*) AS learners FROM (" + STUDENTS_SIGNED_UP + ") c GROUP BY week",
                new MapSqlParameterSource().addValue("from", from).addValue("to", to),
                (rs, i) -> new CohortSize(rs.getObject("week", LocalDate.class), rs.getLong("learners")));
    }

    /** Weeks are Monday-based like date_trunc; only the first {@code weeks} weeks after each sign-up week. */
    public List<CohortWeek> cohortWeeks(LocalDateTime from, LocalDateTime to, int weeks) {
        return jdbc.query("""
                SELECT c.week,
                       (CAST(date_trunc('week', CAST(a.activity_date AS timestamp)) AS date) - c.week) / 7 AS week_offset,
                       COUNT(DISTINCT c.id) AS learners
                FROM (%s) c
                JOIN student_daily_activity a ON a.student_id = c.id AND a.activity_count > 0
                     AND a.activity_date >= c.week AND a.activity_date < c.week + CAST(:days AS integer)
                GROUP BY 1, 2
                """.formatted(STUDENTS_SIGNED_UP), new MapSqlParameterSource().addValue("from", from)
                        .addValue("to", to).addValue("days", weeks * 7),
                (rs, i) -> new CohortWeek(rs.getObject("week", LocalDate.class), rs.getInt("week_offset"),
                        rs.getLong("learners")));
    }

    /** Current streak of active, non-deleted learners; a streak whose last day is before yesterday is broken. */
    public StreakBands streakBands(LocalDate today) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE streak = 0) AS no_streak,
                       COUNT(*) FILTER (WHERE streak BETWEEN 1 AND 2) AS one_to_two,
                       COUNT(*) FILTER (WHERE streak BETWEEN 3 AND 6) AS three_to_six,
                       COUNT(*) FILTER (WHERE streak BETWEEN 7 AND 29) AS one_to_four_weeks,
                       COUNT(*) FILTER (WHERE streak >= 30) AS month_or_more
                FROM (SELECT CASE WHEN s.last_activity_date >= :yesterday THEN s.current_streak ELSE 0 END AS streak
                      FROM users u LEFT JOIN student_stats s ON s.student_id = u.id
                      WHERE u.role = 'STUDENT' AND u.is_active AND u.deleted_at IS NULL) t
                """, new MapSqlParameterSource("yesterday", today.minusDays(1)),
                (rs, i) -> new StreakBands(rs.getLong("no_streak"), rs.getLong("one_to_two"), rs.getLong("three_to_six"),
                        rs.getLong("one_to_four_weeks"), rs.getLong("month_or_more")));
    }

    public long deletionRequests(LocalDateTime from, LocalDateTime to) {
        return count("SELECT COUNT(*) FROM account_deletion_requests WHERE requested_at >= :from AND requested_at < :to",
                new MapSqlParameterSource().addValue("from", from).addValue("to", to));
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value != null ? value : 0;
    }
}
