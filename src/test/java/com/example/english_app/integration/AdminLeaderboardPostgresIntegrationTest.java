package com.example.english_app.integration;

import com.example.english_app.repository.leaderboard.AdminLeaderboardStore;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore.Exclusion;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore.RankedStudent;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The admin leaderboard queries against a real database: paging, search, exclusions and job-run history. */
@DataJpaTest
@Import({AdminLeaderboardStore.class, LeaderboardJobRunStore.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AdminLeaderboardPostgresIntegrationTest {

    private static final LocalDate FROM = LocalDate.of(2097, 1, 5);
    private static final LocalDate TO = LocalDate.of(2097, 1, 11);
    private static final LocalDateTime AT = LocalDateTime.of(2097, 1, 6, 9, 0);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private AdminLeaderboardStore store;
    @Autowired private LeaderboardJobRunStore jobRuns;
    @Autowired private JdbcTemplate jdbc;

    private Long alice;
    private Long percent;
    private Long carol;
    private Long admin;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM student_daily_activity WHERE activity_date >= ?", FROM);
        alice = student("Alice Nguyen", "alice-" + UUID.randomUUID() + "@example.test", 300);
        percent = student("50%_off Tran", "pct-" + UUID.randomUUID() + "@example.test", 200);
        carol = student("Carol Le", "carol-" + UUID.randomUUID() + "@example.test", 100);
        admin = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Boss Admin', 'ADMIN', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "admin-" + UUID.randomUUID() + "@example.test");
    }

    private Long student(String name, String email, int xp) {
        Long id = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', ?, 'STUDENT', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, email, name);
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, 1, ?, ?)
                """, id, AT.toLocalDate(), xp, AT);
        return id;
    }

    @Test
    void pagesInRankOrderWithTotals() {
        List<RankedStudent> first = store.page("XP", FROM, TO, "", 2, 0);
        List<RankedStudent> second = store.page("XP", FROM, TO, "", 2, 2);

        assertThat(first).extracting(RankedStudent::userId).containsExactly(alice, percent);
        assertThat(second).extracting(RankedStudent::userId).containsExactly(carol);
        assertThat(first.getFirst().totalParticipants()).isEqualTo(3);
        assertThat(first.getFirst().matched()).isEqualTo(3);
        assertThat(second.getFirst().rank()).isEqualTo(3);
    }

    @Test
    void searchFiltersByNameOrEmailButKeepsTheRealRank() {
        List<RankedStudent> byName = store.page("XP", FROM, TO, "carol", 20, 0);

        assertThat(byName).extracting(RankedStudent::userId).containsExactly(carol);
        assertThat(byName.getFirst().rank()).isEqualTo(3);
        assertThat(byName.getFirst().totalParticipants()).isEqualTo(3);
        assertThat(byName.getFirst().matched()).isEqualTo(1);
        assertThat(store.page("XP", FROM, TO, "ALICE-", 20, 0)).extracting(RankedStudent::userId).containsExactly(alice);
    }

    @Test
    void searchTreatsLikeWildcardsAsPlainText() {
        assertThat(store.page("XP", FROM, TO, "%", 20, 0)).extracting(RankedStudent::userId).containsExactly(percent);
        assertThat(store.page("XP", FROM, TO, "_", 20, 0)).extracting(RankedStudent::userId).containsExactly(percent);
        assertThat(store.page("XP", FROM, TO, "zzz-no-match", 20, 0)).isEmpty();
    }

    @Test
    void exclusionsRemoveFromRankingAndCanBeListedUpdatedAndLifted() {
        store.exclude(alice, "gian lận", admin);
        store.exclude(alice, "gian lận XP", admin);

        assertThat(store.page("XP", FROM, TO, "", 20, 0)).extracting(RankedStudent::userId).containsExactly(percent, carol);
        List<Exclusion> exclusions = store.exclusions();
        assertThat(exclusions).filteredOn(e -> e.userId() == alice).singleElement().satisfies(e -> {
            assertThat(e.reason()).isEqualTo("gian lận XP");
            assertThat(e.excludedByName()).isEqualTo("Boss Admin");
        });

        assertThat(store.include(alice)).isTrue();
        assertThat(store.include(alice)).isFalse();
        assertThat(store.page("XP", FROM, TO, "", 20, 0)).extracting(RankedStudent::userId).containsExactly(alice, percent, carol);
    }

    @Test
    void jobRunHistoryIsNewestFirstAndRunningRowsExpire() {
        LocalDate today = LocalDate.of(2097, 1, 6);
        jobRuns.start("IT_ADMIN_JOB", today.minusDays(1), false, AT.minusDays(1));
        jobRuns.finish("IT_ADMIN_JOB", today.minusDays(1), "SUCCESS", 5, 2, 3, null, AT.minusDays(1).plusMinutes(2));
        jobRuns.start("IT_ADMIN_JOB", today, true, AT);

        assertThat(jobRuns.recent("IT_ADMIN_JOB", 1000))
                .extracting(LeaderboardJobRunStore.JobRun::runDate).containsExactly(today, today.minusDays(1));
        assertThat(jobRuns.isRunning("IT_ADMIN_JOB", today, AT.minusMinutes(60))).isTrue();
        assertThat(jobRuns.isRunning("IT_ADMIN_JOB", today, AT.plusMinutes(1))).isFalse();
        assertThat(jobRuns.isRunning("IT_ADMIN_JOB", today.minusDays(1), AT.minusDays(2))).isFalse();
    }
}
