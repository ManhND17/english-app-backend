package com.example.english_app.integration;

import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.leaderboard.LeaderboardSnapshotStore;
import com.example.english_app.service.leaderboard.RankedEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V114 against a real database: snapshot and job-run stores, and the widened notification type constraint. */
@DataJpaTest
@Import({LeaderboardSnapshotStore.class, LeaderboardJobRunStore.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LeaderboardSnapshotPostgresIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2098, 3, 4);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LeaderboardSnapshotStore snapshots;
    @Autowired private LeaderboardJobRunStore jobRuns;
    @Autowired private JdbcTemplate jdbc;

    private Long courseId;

    @BeforeEach
    void seed() {
        Long teacher = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Teacher', 'TEACHER', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-snap-" + UUID.randomUUID() + "@example.test");
        courseId = jdbc.queryForObject("INSERT INTO classes (name, teacher_id, is_active, created_at) "
                + "VALUES ('IT snap class', ?, true, now()) RETURNING id", Long.class, teacher);
    }

    @Test
    void replaceStoresRanksAndIsRepeatableForTheSameDay() {
        snapshots.replace("GLOBAL", null, "XP", "WEEKLY", DAY, List.of(new RankedEntry(1L, 1, 90), new RankedEntry(2L, 2, 40)));
        snapshots.replace("GLOBAL", null, "XP", "WEEKLY", DAY, List.of(new RankedEntry(1L, 2, 95), new RankedEntry(3L, 1, 99)));

        assertThat(snapshots.ranksOn("GLOBAL", null, "XP", "WEEKLY", DAY)).isEqualTo(Map.of(1L, 2, 3L, 1));
    }

    @Test
    void scopesAndDaysAreIsolated() {
        snapshots.replace("COURSE", courseId, "XP", "COURSE", DAY, List.of(new RankedEntry(1L, 1, 10)));
        snapshots.replace("GLOBAL", null, "XP", "WEEKLY", DAY, List.of(new RankedEntry(1L, 5, 10)));

        assertThat(snapshots.ranksOn("COURSE", courseId, "XP", "COURSE", DAY)).isEqualTo(Map.of(1L, 1));
        assertThat(snapshots.ranksOn("GLOBAL", null, "XP", "WEEKLY", DAY)).isEqualTo(Map.of(1L, 5));
        assertThat(snapshots.ranksOn("GLOBAL", null, "XP", "WEEKLY", DAY.minusDays(1))).isEmpty();
        assertThat(snapshots.ranksOn("GLOBAL", null, "STUDY_TIME", "WEEKLY", DAY)).isEmpty();
    }

    @Test
    void deleteOlderThanRemovesOnlyOldSnapshotsAndTheirEntries() {
        snapshots.replace("GLOBAL", null, "XP", "WEEKLY", DAY.minusDays(20), List.of(new RankedEntry(1L, 1, 10)));
        snapshots.replace("GLOBAL", null, "XP", "WEEKLY", DAY, List.of(new RankedEntry(1L, 1, 10)));

        snapshots.deleteOlderThan(DAY.minusDays(14));

        assertThat(snapshots.ranksOn("GLOBAL", null, "XP", "WEEKLY", DAY.minusDays(20))).isEmpty();
        assertThat(snapshots.ranksOn("GLOBAL", null, "XP", "WEEKLY", DAY)).hasSize(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM leaderboard_snapshot_entries e
                LEFT JOIN leaderboard_snapshots s ON s.id = e.snapshot_id WHERE s.id IS NULL
                """, Integer.class)).isZero();
    }

    @Test
    void courseSnapshotWithoutCourseIsRejectedByTheDatabase() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO leaderboard_snapshots (scope, course_id, metric, period, snapshot_date)
                VALUES ('COURSE', NULL, 'XP', 'COURSE', ?)
                """, DAY)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void jobRunRestartsTheSameRowOnRerun() {
        LocalDateTime t = LocalDateTime.of(2098, 3, 4, 19, 30);
        jobRuns.start("IT_JOB", DAY, false, t);
        jobRuns.finish("IT_JOB", DAY, "FAILED", 0, 0, 0, "boom", t.plusMinutes(1));
        jobRuns.start("IT_JOB", DAY, true, t.plusMinutes(5));

        Map<String, Object> row = jdbc.queryForMap("SELECT * FROM leaderboard_job_runs WHERE job_type = 'IT_JOB' AND run_date = ?", DAY);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM leaderboard_job_runs WHERE job_type = 'IT_JOB'", Integer.class)).isEqualTo(1);
        assertThat(row.get("status")).isEqualTo("RUNNING");
        assertThat(row.get("dry_run")).isEqualTo(true);
        assertThat(row.get("error")).isNull();
        assertThat(row.get("finished_at")).isNull();

        jobRuns.finish("IT_JOB", DAY, "SUCCESS", 7, 2, 3, null, t.plusMinutes(9));
        assertThat(jdbc.queryForObject("SELECT global_notifications FROM leaderboard_job_runs WHERE job_type = 'IT_JOB'", Integer.class)).isEqualTo(7);
    }

    @Test
    void notificationsAcceptTheLeaderboardTypes() {
        Long user = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'N', 'STUDENT', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-snap-n-" + UUID.randomUUID() + "@example.test");
        for (String type : List.of("LEADERBOARD_GLOBAL", "LEADERBOARD_COURSE")) {
            jdbc.update("INSERT INTO notifications (user_id, type, title, body, is_read, created_at) VALUES (?, ?, 't', 'b', false, now())",
                    user, type);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class, user)).isEqualTo(2);
    }
}
