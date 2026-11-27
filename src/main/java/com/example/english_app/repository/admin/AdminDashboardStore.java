package com.example.english_app.repository.admin;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.StatsGranularity;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Counting queries behind the admin dashboard; every figure is computed in the database over all rows.
 * A course is "open" while it is active and not ENDED. Time ranges are half-open [from, to) in business wall-clock
 * time, and store orders are production purchases only, like the subscription insights.
 */
@Repository
@RequiredArgsConstructor
public class AdminDashboardStore {

    public record CourseStatusCount(CourseStatus status, boolean active, long total) {
    }

    /** How many rows match, and the names of the newest few. */
    public record Sample(long total, List<String> names) {
    }

    public record TeacherWorkload(long teacherId, String fullName, long openCourses, long totalCourses,
                                  long activeStudents) {
    }

    public record ContentCounts(long vocabularyTotal, long vocabularyPublished, long topicsActive,
                                long topicsWithoutWords, long exercisesDraft, long exercisesPublished,
                                long speakingTotal, long speakingActive, long ipaPhonemes, long announcements) {
    }

    public record QuestionCell(CefrLevel level, Skill skill, long active) {
    }

    /** Distinct learners who studied on the day, in the 7 days and in the 30 days ending on it. */
    public record ActiveLearners(long day, long week, long month) {
    }

    public record SignupPoint(LocalDate bucket, long total, long students) {
    }

    public record CountPoint(LocalDate bucket, long total) {
    }

    public record MoneyPoint(LocalDate bucket, long count, BigDecimal amount) {
    }

    public record PlanRevenue(PlanName plan, long orders, BigDecimal amount) {
    }

    private static final String OPEN_COURSE = "c.is_active AND c.status <> 'ENDED'";

    private final NamedParameterJdbcTemplate jdbc;

    public List<CourseStatusCount> courseStatusCounts() {
        return jdbc.query("SELECT c.status, c.is_active, COUNT(*) AS total FROM courses c GROUP BY c.status, c.is_active",
                new MapSqlParameterSource(),
                (rs, i) -> new CourseStatusCount(CourseStatus.valueOf(rs.getString("status")),
                        rs.getBoolean("is_active"), rs.getLong("total")));
    }

    /** Open courses whose teacher is locked or deleted: nobody can teach them. */
    public Sample openCoursesWithUnavailableTeacher(int limit) {
        return sample("""
                SELECT c.name, COUNT(*) OVER () AS total
                FROM courses c JOIN users t ON t.id = c.teacher_id
                WHERE %s AND (NOT t.is_active OR t.deleted_at IS NOT NULL)
                ORDER BY c.id DESC LIMIT :limit
                """.formatted(OPEN_COURSE), limit);
    }

    public Sample openCoursesWithoutSchedule(int limit) {
        return sample("""
                SELECT c.name, COUNT(*) OVER () AS total
                FROM courses c
                WHERE %s AND (c.start_date IS NULL OR c.end_date IS NULL)
                ORDER BY c.id DESC LIMIT :limit
                """.formatted(OPEN_COURSE), limit);
    }

    public List<TeacherWorkload> teacherWorkloads(int limit) {
        return jdbc.query("""
                SELECT t.id, t.full_name,
                       COUNT(*) FILTER (WHERE %s) AS open_courses,
                       COUNT(*) AS total_courses,
                       COALESCE(SUM(s.students) FILTER (WHERE %s), 0) AS active_students
                FROM courses c
                JOIN users t ON t.id = c.teacher_id
                LEFT JOIN (SELECT course_id, COUNT(*) AS students FROM course_students
                           WHERE status = 'ACTIVE' GROUP BY course_id) s ON s.course_id = c.id
                WHERE t.deleted_at IS NULL
                GROUP BY t.id, t.full_name
                ORDER BY open_courses DESC, active_students DESC, total_courses DESC, t.id
                LIMIT :limit
                """.formatted(OPEN_COURSE, OPEN_COURSE), new MapSqlParameterSource("limit", limit),
                (rs, i) -> new TeacherWorkload(rs.getLong("id"), rs.getString("full_name"),
                        rs.getLong("open_courses"), rs.getLong("total_courses"), rs.getLong("active_students")));
    }

    public ContentCounts contentCounts() {
        return jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM vocabulary) AS vocabulary_total,
                       (SELECT COUNT(*) FROM vocabulary WHERE status = 'PUBLISHED') AS vocabulary_published,
                       (SELECT COUNT(*) FROM topics WHERE is_active) AS topics_active,
                       (SELECT COUNT(*) FROM topics t WHERE t.is_active AND NOT EXISTS (
                            SELECT 1 FROM vocabulary v WHERE v.topic_id = t.id AND v.status = 'PUBLISHED'))
                           AS topics_without_words,
                       (SELECT COUNT(*) FROM skill_exercises WHERE status = 'DRAFT') AS exercises_draft,
                       (SELECT COUNT(*) FROM skill_exercises WHERE status = 'PUBLISHED') AS exercises_published,
                       (SELECT COUNT(*) FROM speaking_scenarios WHERE owner_id IS NULL) AS speaking_total,
                       (SELECT COUNT(*) FROM speaking_scenarios WHERE owner_id IS NULL AND is_active) AS speaking_active,
                       (SELECT COUNT(*) FROM ipa_phonemes) AS ipa_phonemes,
                       (SELECT COUNT(*) FROM announcements) AS announcements
                """, new MapSqlParameterSource(),
                (rs, i) -> new ContentCounts(rs.getLong("vocabulary_total"), rs.getLong("vocabulary_published"),
                        rs.getLong("topics_active"), rs.getLong("topics_without_words"),
                        rs.getLong("exercises_draft"), rs.getLong("exercises_published"),
                        rs.getLong("speaking_total"), rs.getLong("speaking_active"),
                        rs.getLong("ipa_phonemes"), rs.getLong("announcements")));
    }

    /** Only cells that have at least one active question; missing cells are empty. */
    public List<QuestionCell> activeQuestionCells() {
        return jdbc.query("""
                SELECT cefr_level, skill, COUNT(*) AS active FROM questions
                WHERE is_active GROUP BY cefr_level, skill
                """, new MapSqlParameterSource(),
                (rs, i) -> new QuestionCell(CefrLevel.valueOf(rs.getString("cefr_level")),
                        Skill.valueOf(rs.getString("skill")), rs.getLong("active")));
    }

    public long pendingEnrollmentRequests() {
        return count("SELECT COUNT(*) FROM enrollment_requests WHERE status = 'PENDING'", new MapSqlParameterSource());
    }

    /** created_at is TIMESTAMPTZ here, unlike other tables, so the cutoff is computed by the database. */
    public long overdueEnrollmentRequests(int hours) {
        return count("""
                SELECT COUNT(*) FROM enrollment_requests
                WHERE status = 'PENDING' AND created_at < now() - make_interval(hours => :hours)
                """, new MapSqlParameterSource("hours", hours));
    }

    /** Production store subscriptions whose renewal payment failed (grace period or on hold). */
    public long subscriptionsWithPaymentIssue() {
        return count("""
                SELECT COUNT(*) FROM store_subscriptions
                WHERE environment = 'PRODUCTION' AND state IN ('IN_GRACE_PERIOD', 'ON_HOLD')
                """, new MapSqlParameterSource());
    }

    /** A day with only an XP award is not a study day. */
    public ActiveLearners activeLearners(LocalDate day) {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT student_id) FILTER (WHERE activity_date = :day) AS day_learners,
                       COUNT(DISTINCT student_id) FILTER (WHERE activity_date >= :weekFrom) AS week_learners,
                       COUNT(DISTINCT student_id) AS month_learners
                FROM student_daily_activity
                WHERE activity_date >= :monthFrom AND activity_date <= :day AND activity_count > 0
                """, new MapSqlParameterSource().addValue("day", day)
                        .addValue("weekFrom", day.minusDays(6)).addValue("monthFrom", day.minusDays(29)),
                (rs, i) -> new ActiveLearners(rs.getLong("day_learners"), rs.getLong("week_learners"),
                        rs.getLong("month_learners")));
    }

    /**
     * Published exercises with at least {@code minAttempts} submitted attempts in [from, to) averaging below
     * {@code below}; names are titles, lowest average first.
     */
    public Sample lowScoringExercises(LocalDateTime from, LocalDateTime to, int minAttempts, int below, int limit) {
        return sample("""
                SELECT e.title AS name, COUNT(*) OVER () AS total
                FROM skill_exercise_attempts a JOIN skill_exercises e ON e.id = a.exercise_id
                WHERE e.status = 'PUBLISHED' AND a.status = 'SUBMITTED'
                  AND a.submitted_at >= :from AND a.submitted_at < :to
                GROUP BY e.id, e.title
                HAVING COUNT(*) >= :minAttempts AND AVG(a.score) < :below
                ORDER BY AVG(a.score), e.id
                LIMIT :limit
                """, range(from, to).addValue("minAttempts", minAttempts).addValue("below", below)
                .addValue("limit", limit));
    }

    /**
     * Background jobs waiting or running since before {@code before}: their worker is down or keeps failing. A job
     * waiting for a retry scheduled later is not stuck.
     */
    public long stuckJobs(LocalDateTime before) {
        return count("""
                SELECT (SELECT COUNT(*) FROM learning_events
                        WHERE (status = 'PENDING' AND next_retry_at < :before)
                           OR (status = 'PROCESSING' AND processing_started_at < :before))
                     + (SELECT COUNT(*) FROM roadmap_generation_jobs
                        WHERE (status = 'PENDING' AND available_at < :before)
                           OR (status = 'PROCESSING' AND locked_at < :before))
                     + (SELECT COUNT(*) FROM notification_outbox
                        WHERE (status = 'PENDING' AND available_at < :before)
                           OR (status = 'PROCESSING' AND locked_at < :before))
                     + (SELECT COUNT(*) FROM account_deletion_requests
                        WHERE (status = 'PENDING' AND available_at < :before)
                           OR (status = 'PROCESSING' AND locked_at < :before))
                     + (SELECT COUNT(*) FROM speaking_jobs
                        WHERE (status = 'PENDING' AND available_at < :before)
                           OR (status = 'RUNNING' AND COALESCE(started_at, updated_at) < :before))
                     + (SELECT COUNT(*) FROM failed_jobs WHERE status = 'PENDING' AND created_at < :before)
                """, new MapSqlParameterSource("before", before));
    }

    public List<SignupPoint> signupSeries(StatsGranularity granularity, LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT CAST(date_trunc(CAST(:unit AS text), created_at) AS date) AS bucket,
                       COUNT(*) AS total, COUNT(*) FILTER (WHERE role = 'STUDENT') AS students
                FROM users WHERE created_at >= :from AND created_at < :to
                GROUP BY 1 ORDER BY 1
                """, range(from, to).addValue("unit", granularity.sqlUnit()),
                (rs, i) -> new SignupPoint(rs.getObject("bucket", LocalDate.class), rs.getLong("total"),
                        rs.getLong("students")));
    }

    /** Learners with at least one study session per bucket; an XP award alone does not count as studying. */
    public List<CountPoint> activeLearnerSeries(StatsGranularity granularity, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT CAST(date_trunc(CAST(:unit AS text), CAST(activity_date AS timestamp)) AS date) AS bucket,
                       COUNT(DISTINCT student_id) AS total
                FROM student_daily_activity
                WHERE activity_date >= :from AND activity_date < :to AND activity_count > 0
                GROUP BY 1 ORDER BY 1
                """, new MapSqlParameterSource().addValue("from", from).addValue("to", to)
                        .addValue("unit", granularity.sqlUnit()),
                (rs, i) -> new CountPoint(rs.getObject("bucket", LocalDate.class), rs.getLong("total")));
    }

    public long activeLearners(LocalDate from, LocalDate to) {
        return count("""
                SELECT COUNT(DISTINCT student_id) FROM student_daily_activity
                WHERE activity_date >= :from AND activity_date < :to AND activity_count > 0
                """, new MapSqlParameterSource().addValue("from", from).addValue("to", to));
    }

    public List<MoneyPoint> purchaseSeries(StatsGranularity granularity, LocalDateTime from, LocalDateTime to) {
        return moneySeries("purchased_at", granularity, from, to);
    }

    public List<MoneyPoint> refundSeries(StatsGranularity granularity, LocalDateTime from, LocalDateTime to) {
        return moneySeries("refunded_at", granularity, from, to);
    }

    public List<PlanRevenue> purchasesByPlan(LocalDateTime from, LocalDateTime to) {
        return jdbc.query("""
                SELECT p.name, COUNT(*) AS orders, SUM(o.amount) AS amount
                FROM store_orders o JOIN subscription_plans p ON p.id = o.plan_id
                WHERE o.environment = 'PRODUCTION' AND o.purchased_at >= :from AND o.purchased_at < :to
                GROUP BY p.name
                """, range(from, to),
                (rs, i) -> new PlanRevenue(PlanName.valueOf(rs.getString("name")), rs.getLong("orders"),
                        rs.getBigDecimal("amount")));
    }

    /** {@code column} is one of two constants above, never input. */
    private List<MoneyPoint> moneySeries(String column, StatsGranularity granularity, LocalDateTime from,
                                         LocalDateTime to) {
        return jdbc.query("""
                SELECT CAST(date_trunc(CAST(:unit AS text), %1$s) AS date) AS bucket,
                       COUNT(*) AS orders, SUM(amount) AS amount
                FROM store_orders
                WHERE environment = 'PRODUCTION' AND %1$s >= :from AND %1$s < :to
                GROUP BY 1 ORDER BY 1
                """.formatted(column), range(from, to).addValue("unit", granularity.sqlUnit()),
                (rs, i) -> new MoneyPoint(rs.getObject("bucket", LocalDate.class), rs.getLong("orders"),
                        rs.getBigDecimal("amount")));
    }

    private Sample sample(String sql, int limit) {
        return sample(sql, new MapSqlParameterSource("limit", limit));
    }

    private Sample sample(String sql, MapSqlParameterSource params) {
        List<String> names = new ArrayList<>();
        long[] total = {0};
        jdbc.query(sql, params, rs -> {
            names.add(rs.getString("name"));
            total[0] = rs.getLong("total");
        });
        return new Sample(total[0], names);
    }

    private long count(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value != null ? value : 0;
    }

    private static MapSqlParameterSource range(LocalDateTime from, LocalDateTime to) {
        return new MapSqlParameterSource().addValue("from", from).addValue("to", to);
    }
}
