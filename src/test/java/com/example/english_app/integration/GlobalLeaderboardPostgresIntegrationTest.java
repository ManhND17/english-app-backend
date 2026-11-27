package com.example.english_app.integration;

import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V112-V113 against a real database: the ranking SQL behind the global leaderboard. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class GlobalLeaderboardPostgresIntegrationTest {

    private static final LocalDate FROM = LocalDate.of(2099, 1, 5);
    private static final LocalDate TO = LocalDate.of(2099, 1, 11);
    private static final LocalDateTime EARLY = LocalDateTime.of(2099, 1, 5, 8, 0);
    private static final LocalDateTime LATE = LocalDateTime.of(2099, 1, 6, 8, 0);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private GlobalLeaderboardRepository repository;
    @Autowired private StudentDailyActivityRepository dailyActivity;
    @Autowired private JdbcTemplate jdbc;

    private Long first;
    private Long tiedEarly;
    private Long tiedLate;
    private Long lowest;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM student_daily_activity WHERE activity_date >= ?", FROM);
        first = student(true, true);
        tiedEarly = student(true, true);
        tiedLate = student(true, true);
        lowest = student(true, true);
        activity(first, 100, 600, EARLY);
        activity(tiedEarly, 50, 1200, EARLY);
        activity(tiedLate, 50, 60, LATE);
        activity(lowest, 5, 0, EARLY);
    }

    private Long student(boolean active, boolean visible) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                                   leaderboard_visible, created_at, updated_at)
                VALUES (?, 'x', 'Lb tester', 'STUDENT', 'LOCAL', 'vi', ?, ?, now(), now()) RETURNING id
                """, Long.class, "it-lb-" + UUID.randomUUID() + "@example.test", active, visible);
    }

    private void activity(Long studentId, int xp, int measuredSeconds, LocalDateTime updatedAt) {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, ?, 0, 1, ?, ?)
                """, studentId, updatedAt.toLocalDate(), measuredSeconds, xp, updatedAt);
    }

    private List<RankedRow> ranked(String metric, int limit, long viewer, int radius) {
        return repository.findRanked(metric, FROM, TO, limit, viewer, radius);
    }

    @Test
    void ranksByScoreSharesRankOnTiesAndBreaksPositionByWhoScoredFirst() {
        List<RankedRow> rows = ranked("XP", 10, -1, 0);

        assertThat(rows).extracting(RankedRow::getStudentId).containsExactly(first, tiedEarly, tiedLate, lowest);
        assertThat(rows).extracting(RankedRow::getRnk).containsExactly(1L, 2L, 2L, 4L);
        assertThat(rows).extracting(RankedRow::getPos).containsExactly(1L, 2L, 3L, 4L);
        assertThat(rows).extracting(RankedRow::getTotal).containsOnly(4L);
    }

    @Test
    void studyTimeMetricSumsMinutes() {
        List<RankedRow> rows = ranked("STUDY_TIME", 10, -1, 0);

        assertThat(rows).extracting(RankedRow::getStudentId).containsExactly(tiedEarly, first, tiedLate);
        assertThat(rows).extracting(RankedRow::getScore).containsExactly(20L, 10L, 1L);
    }

    @Test
    void returnsViewerAndNeighboursBeyondTheLimit() {
        List<RankedRow> rows = ranked("XP", 1, tiedLate, 1);

        assertThat(rows).extracting(RankedRow::getStudentId).containsExactly(first, tiedEarly, tiedLate, lowest);
    }

    @Test
    void limitZeroReturnsOnlyTheViewer() {
        List<RankedRow> rows = ranked("XP", 0, tiedLate, 0);

        assertThat(rows).extracting(RankedRow::getStudentId).containsExactly(tiedLate);
    }

    @Test
    void excludesHiddenInactiveAndExcludedAccounts() {
        Long hidden = student(true, false);
        Long inactive = student(false, true);
        Long excluded = student(true, true);
        for (Long id : List.of(hidden, inactive, excluded)) {
            activity(id, 999, 0, EARLY);
        }
        jdbc.update("INSERT INTO leaderboard_exclusions (user_id, reason) VALUES (?, 'test')", excluded);

        List<RankedRow> rows = ranked("XP", 10, -1, 0);

        assertThat(rows).extracting(RankedRow::getStudentId).containsExactly(first, tiedEarly, tiedLate, lowest);
    }

    @Test
    void ignoresActivityOutsideThePeriodAndZeroScores() {
        Long outside = student(true, true);
        activity(outside, 500, 0, LocalDateTime.of(2099, 1, 20, 8, 0));
        Long zero = student(true, true);
        activity(zero, 0, 0, EARLY);

        List<RankedRow> rows = ranked("XP", 10, -1, 0);

        assertThat(rows).extracting(RankedRow::getStudentId).doesNotContain(outside, zero);
    }

    @Test
    void xpUpsertAccumulatesWithinADayWithoutCountingAsAStudySession() {
        Long fresh = student(true, true);
        LocalDate day = LocalDate.of(2099, 1, 8);

        dailyActivity.addXp(fresh, day, 5, LATE);
        dailyActivity.addXp(fresh, day, 7, LATE);

        assertThat(jdbc.queryForObject(
                "SELECT xp_earned FROM student_daily_activity WHERE student_id = ? AND activity_date = ?",
                Integer.class, fresh, day)).isEqualTo(12);
        assertThat(jdbc.queryForObject(
                "SELECT activity_count FROM student_daily_activity WHERE student_id = ? AND activity_date = ?",
                Integer.class, fresh, day)).isZero();
    }

    @Test
    void courseActivityIgnoresDaysBeforeJoiningAndAfterThePeriodAndOtherCourses() {
        Long teacher = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Teacher', 'TEACHER', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-lb-teacher-" + UUID.randomUUID() + "@example.test");
        Long course = jdbc.queryForObject("INSERT INTO courses (name, teacher_id, is_active, created_at) "
                + "VALUES ('IT lb class', ?, true, now()) RETURNING id", Long.class, teacher);
        Long latecomer = student(true, true);
        Long outsider = student(true, true);
        jdbc.update("INSERT INTO course_students (course_id, student_id, status, joined_at) VALUES (?, ?, 'ACTIVE', ?)",
                course, latecomer, LocalDateTime.of(2099, 1, 7, 12, 0));
        activity(latecomer, 40, 600, LocalDateTime.of(2099, 1, 6, 9, 0));
        activity(latecomer, 10, 120, LocalDateTime.of(2099, 1, 7, 9, 0));
        activity(latecomer, 5, 60, LocalDateTime.of(2099, 1, 9, 9, 0));
        activity(latecomer, 500, 6000, LocalDateTime.of(2099, 1, 20, 9, 0));
        activity(outsider, 999, 9999, EARLY);

        var totals = dailyActivity.sumCourseActivity(course, FROM, TO);

        assertThat(totals).hasSize(1);
        assertThat(totals.getFirst().getStudentId()).isEqualTo(latecomer);
        assertThat(totals.getFirst().getXp()).isEqualTo(15L);
        assertThat(totals.getFirst().getStudyMinutes()).isEqualTo(3L);
    }
}
