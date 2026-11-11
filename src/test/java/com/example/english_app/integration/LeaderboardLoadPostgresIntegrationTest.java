package com.example.english_app.integration;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.repository.leaderboard.AdminLeaderboardStore;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository;
import com.example.english_app.repository.leaderboard.GlobalLeaderboardRepository.RankedRow;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueCohortPlanner;
import com.example.english_app.service.league.LeagueMessages;
import com.example.english_app.service.league.LeagueService;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Load test of the ranking queries and the weekly league job with 100,000 students and two weeks of activity.
 * Off by default; run it against a disposable database with LEADERBOARD_LOAD_TEST=true. Everything rolls back.
 * Timings are printed as LOADTEST lines; the assertions are deliberately generous ceilings, not benchmarks.
 */
@DataJpaTest
@Import({LeagueStore.class, LeaderboardJobRunStore.class, AdminLeaderboardStore.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(named = "LEADERBOARD_LOAD_TEST", matches = "true")
@EnabledIfEnvironmentVariable(named = "ONBOARDING_TEST_JDBC_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LeaderboardLoadPostgresIntegrationTest {

    private static final int STUDENTS = 100_000;
    private static final LocalDate MONDAY = LocalDate.of(2095, 1, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private GlobalLeaderboardRepository ranking;
    @Autowired private AdminLeaderboardStore adminStore;
    @Autowired private LeagueStore leagueStore;
    @Autowired private LeaderboardJobRunStore jobRuns;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private static <T> T timed(String name, Supplier<T> action, long ceilingMs) {
        long start = System.nanoTime();
        T result = action.get();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        System.out.println("LOADTEST " + name + " ms=" + elapsedMs);
        assertThat(elapsedMs).as(name).isLessThan(ceilingMs);
        return result;
    }

    private void seed() {
        long start = System.nanoTime();
        jdbc.update("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                SELECT 'it-load-' || g || '@example.test', 'x', 'Load tester ' || g, 'STUDENT', 'LOCAL', 'vi', true, now(), now()
                FROM generate_series(1, ?) g
                """, STUDENTS);
        // about 70% of students are active on any day, with 5 to 150 XP and 0 to 90 minutes
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                SELECT u.id, d::date, (random() * 5400)::int, 0, 1, 5 + (random() * 145)::int,
                       d + ((random() * 12 + 8) || ' hours')::interval
                FROM users u CROSS JOIN generate_series(?::date, (?::date + 6), interval '1 day') d
                WHERE u.email LIKE 'it-load-%' AND random() < 0.7
                """, PREVIOUS_MONDAY, MONDAY);
        jdbc.execute("ANALYZE users");
        jdbc.execute("ANALYZE student_daily_activity");
        System.out.println("LOADTEST seed ms=" + (System.nanoTime() - start) / 1_000_000);
    }

    @Test
    void rankingQueriesAndTheWeeklyJobStayFastAt100kStudents() {
        seed();
        LocalDate to = MONDAY.plusDays(6);
        Long viewer = jdbc.queryForObject("SELECT id FROM users WHERE email = 'it-load-50000@example.test'", Long.class);

        List<RankedRow> top = timed("global top50 + viewer window (XP weekly)",
                () -> ranking.findRanked("XP", MONDAY, to, 50, viewer, 3), 3_000);
        assertThat(top.size()).isBetween(50, 60);
        timed("global viewer only (home widget)", () -> ranking.findRanked("XP", MONDAY, to, 0, viewer, 0), 3_000);
        timed("global top50 (study time)", () -> ranking.findRanked("STUDY_TIME", MONDAY, to, 50, viewer, 3), 3_000);
        List<RankedRow> everyone = timed("global full ranking (daily notification input)",
                () -> ranking.findRanked("XP", MONDAY, to, Integer.MAX_VALUE, -1L, 0), 15_000);
        assertThat(everyone.size()).isGreaterThan(STUDENTS * 9 / 10);
        timed("admin page deep offset 50000",
                () -> adminStore.page("XP", MONDAY, to, "", 20, 50_000), 5_000);
        timed("admin search by name",
                () -> adminStore.page("XP", MONDAY, to, "Load tester 12345", 20, 0), 5_000);
        timed("all-time ranking top50 (two weeks of data)",
                () -> ranking.findRanked("XP", LocalDate.of(2000, 1, 1), to, 50, viewer, 3), 5_000);

        // The weekly job: previous week's cohorts of 30 are settled, everyone is placed into the new week.
        List<Long> ids = jdbc.queryForList("SELECT id FROM users WHERE email LIKE 'it-load-%' ORDER BY id", Long.class);
        long seedStart = System.nanoTime();
        for (List<Long> group : LeagueCohortPlanner.split(ids, 30, 1L)) {
            leagueStore.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, group);
        }
        System.out.println("LOADTEST create " + (ids.size() / 30 + 1) + " cohorts ms=" + (System.nanoTime() - seedStart) / 1_000_000);

        NotificationOutboxService outbox = mock(NotificationOutboxService.class);
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(true);
        LeagueProperties properties = new LeagueProperties();
        properties.setEnabled(true);
        Clock clock = Clock.fixed(MONDAY.atStartOfDay(AppTimeZone.ZONE).plusMinutes(5).toInstant(), AppTimeZone.ZONE);
        LeagueService league = new LeagueService(leagueStore, jobRuns, userRepository, outbox, new LeagueMessages(),
                properties, com.example.english_app.service.league.LeagueTestSupport.weekConfigsFrom(properties), clock);

        LeagueService.RunResult result = timed("weekly league job (settle + place + notify) for 100k students",
                () -> league.runDaily(MONDAY), 300_000);

        System.out.println("LOADTEST league result=" + result);
        assertThat(result.failures()).isZero();
        assertThat(result.cohortsSettled()).isGreaterThan(3_000);
        assertThat(result.placed()).isGreaterThan(STUDENTS * 9 / 10);
        timed("league standings of one cohort", () -> {
            Long member = jdbc.queryForObject("SELECT user_id FROM league_members WHERE week_start = ? LIMIT 1", Long.class, MONDAY);
            var cohort = leagueStore.cohortOf(member, MONDAY).orElseThrow();
            return leagueStore.rankedMembers(cohort.id(), MONDAY, to);
        }, 1_000);
    }
}
