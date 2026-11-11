package com.example.english_app.integration;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.LeagueProperties;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.repository.leaderboard.LeaderboardJobRunStore;
import com.example.english_app.repository.league.LeagueStore;
import com.example.english_app.repository.league.LeagueStore.CohortRef;
import com.example.english_app.repository.league.LeagueStore.RankedMember;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueMessages;
import com.example.english_app.service.league.LeagueService;
import com.example.english_app.service.notification.NotificationOutboxService;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Weekly leagues against a real database: settling, placing and the concurrency of late joiners. */
@DataJpaTest
@Import({LeagueStore.class, LeaderboardJobRunStore.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LeaguePostgresIntegrationTest {

    /** Far in the future so nothing else in the shared test database can collide with these weeks. */
    private static final LocalDate MONDAY = LocalDate.of(2096, 1, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);
    private static final String EMAIL_PREFIX = "it-league-";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LeagueStore store;
    @Autowired private LeaderboardJobRunStore jobRuns;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;

    private final NotificationOutboxService outbox = mock(NotificationOutboxService.class);

    @BeforeEach
    void cleanWeeks() {
        when(outbox.enqueue(anyLong(), any(), anyString(), anyString(), anyString(), any())).thenReturn(true);
        jdbc.update("DELETE FROM league_cohorts WHERE week_start >= ?", PREVIOUS_MONDAY);
        jdbc.update("DELETE FROM student_daily_activity WHERE activity_date >= ?", PREVIOUS_MONDAY);
    }

    @AfterEach
    void removeCommittedData() {
        jdbc.update("DELETE FROM league_cohorts WHERE week_start >= ?", PREVIOUS_MONDAY);
    }

    private LeagueService service() {
        LeagueProperties properties = new LeagueProperties();
        properties.setEnabled(true);
        Clock clock = Clock.fixed(MONDAY.atStartOfDay(AppTimeZone.ZONE).plusMinutes(5).toInstant(), AppTimeZone.ZONE);
        return new LeagueService(store, jobRuns, userRepository, outbox, new LeagueMessages(), properties,
                com.example.english_app.service.league.LeagueTestSupport.weekConfigsFrom(properties), clock);
    }

    private Long student(boolean visible) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                                   leaderboard_visible, created_at, updated_at)
                VALUES (?, 'x', 'League tester', 'STUDENT', 'LOCAL', 'vi', true, ?, now(), now()) RETURNING id
                """, Long.class, EMAIL_PREFIX + UUID.randomUUID() + "@example.test", visible);
    }

    private void xp(Long userId, LocalDate date, int xp) {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, 1, ?, ?)
                """, userId, date, xp, date.atTime(9, 0));
    }

    private int tierOf(Long userId) {
        return jdbc.queryForObject("SELECT tier FROM league_user_tiers WHERE user_id = ?", Integer.class, userId);
    }

    private String outcomeOf(Long userId) {
        return jdbc.queryForObject("SELECT outcome FROM league_members WHERE user_id = ? AND week_start = ?",
                String.class, userId, PREVIOUS_MONDAY);
    }

    @Test
    void settlesTheFinishedWeekMovesTiersAndPlacesTheNextWeek() {
        List<Long> students = new ArrayList<>();
        for (int i = 1; i <= 12; i++) students.add(student(true));
        Long hidden = student(false);
        List<Long> members = new ArrayList<>(students);
        members.add(hidden);
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, members);
        // students 0..9 earn descending XP, student 10 earns nothing, student 11 earns less than the promotion minimum
        for (int i = 0; i < 10; i++) xp(students.get(i), PREVIOUS_MONDAY.plusDays(1), 1000 - i * 10);
        xp(students.get(11), PREVIOUS_MONDAY.plusDays(2), 5);
        xp(hidden, PREVIOUS_MONDAY.plusDays(1), 5000);

        LeagueService.RunResult result = service().runDaily(MONDAY);

        assertThat(result.cohortsSettled()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM league_cohorts WHERE week_start = ? AND tier = 2",
                String.class, PREVIOUS_MONDAY)).isEqualTo("FINALIZED");
        // 12 eligible members: 4 promoted from the top, the last 2 demoted, the rest stay
        for (int i = 0; i < 4; i++) {
            assertThat(outcomeOf(students.get(i))).isEqualTo("PROMOTED");
            assertThat(tierOf(students.get(i))).isEqualTo(LeagueTier.GOLD.level());
        }
        for (int i = 4; i < 10; i++) {
            assertThat(outcomeOf(students.get(i))).isEqualTo("STAY");
            assertThat(tierOf(students.get(i))).isEqualTo(LeagueTier.SILVER.level());
        }
        assertThat(outcomeOf(students.get(10))).isEqualTo("DEMOTED");
        assertThat(outcomeOf(students.get(11))).isEqualTo("DEMOTED");
        assertThat(tierOf(students.get(11))).isEqualTo(LeagueTier.BRONZE.level());
        // a student who left the leaderboards is neither ranked nor moved
        assertThat(jdbc.queryForObject("SELECT outcome FROM league_members WHERE user_id = ? AND week_start = ?",
                String.class, hidden, PREVIOUS_MONDAY)).isNull();
        assertThat(jdbc.queryForList("SELECT 1 FROM league_user_tiers WHERE user_id = ?", hidden)).isEmpty();

        // next week: everyone with XP is placed at their new tier, nobody without XP
        Map<Integer, Integer> cohortsByTier = new java.util.HashMap<>();
        store.overview(MONDAY).forEach(t -> cohortsByTier.put(t.tier().level(), t.members()));
        assertThat(cohortsByTier).containsEntry(LeagueTier.GOLD.level(), 4)
                .containsEntry(LeagueTier.SILVER.level(), 6).containsEntry(LeagueTier.BRONZE.level(), 1);
        assertThat(store.cohortOf(students.get(10), MONDAY)).isEmpty();
        assertThat(result.placed()).isEqualTo(11);
    }

    @Test
    void runningTheDayTwiceChangesNothingTheSecondTime() {
        List<Long> students = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            Long id = student(true);
            students.add(id);
            xp(id, PREVIOUS_MONDAY.plusDays(1), 100 + i);
        }
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.GOLD, students);
        LeagueService service = service();

        service.runDaily(MONDAY);
        int cohortsAfterFirst = store.cohortCount(MONDAY);
        int membersAfterFirst = jdbc.queryForObject("SELECT count(*) FROM league_members WHERE week_start = ?", Integer.class, MONDAY);
        LeagueService.RunResult second = service.runDaily(MONDAY);

        assertThat(second.cohortsSettled()).isZero();
        assertThat(second.placed()).isZero();
        assertThat(store.cohortCount(MONDAY)).isEqualTo(cohortsAfterFirst);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM league_members WHERE week_start = ?", Integer.class, MONDAY))
                .isEqualTo(membersAfterFirst);
    }

    @Test
    void rankingBreaksTiesByWhoScoredFirstAndHidesIneligibleMembers() {
        Long early = student(true);
        Long late = student(true);
        Long excluded = student(true);
        Long hidden = student(false);
        store.createCohort(MONDAY, LeagueTier.BRONZE, List.of(late, early, excluded, hidden));
        xp(late, MONDAY.plusDays(2), 50);
        xp(early, MONDAY.plusDays(1), 50);
        xp(excluded, MONDAY, 900);
        xp(hidden, MONDAY, 900);
        jdbc.update("INSERT INTO leaderboard_exclusions (user_id, reason) VALUES (?, 'test')", excluded);
        CohortRef cohort = store.cohortOf(early, MONDAY).orElseThrow();

        List<RankedMember> ranked = store.rankedMembers(cohort.id(), MONDAY, MONDAY.plusDays(6));

        assertThat(ranked).extracting(RankedMember::userId).containsExactly(early, late);
        assertThat(ranked).extracting(RankedMember::xp).containsExactly(50L, 50L);
    }

    @Test
    void membersWithoutXpAreStillListedLast() {
        Long active = student(true);
        Long idle = student(true);
        store.createCohort(MONDAY, LeagueTier.BRONZE, List.of(idle, active));
        xp(active, MONDAY, 10);
        CohortRef cohort = store.cohortOf(active, MONDAY).orElseThrow();

        assertThat(store.rankedMembers(cohort.id(), MONDAY, MONDAY.plusDays(6)))
                .extracting(RankedMember::userId, RankedMember::xp).containsExactly(
                        org.assertj.core.groups.Tuple.tuple(active, 10L), org.assertj.core.groups.Tuple.tuple(idle, 0L));
    }

    @Test
    void lateJoinerPlacementIsIdempotentAndFillsTheLeastFullCohort() {
        Long first = student(true);
        Long second = student(true);

        CohortRef placed = store.placeLateJoiner(first, MONDAY, LeagueTier.SILVER, 2);
        CohortRef again = store.placeLateJoiner(first, MONDAY, LeagueTier.SILVER, 2);
        CohortRef sameCohort = store.placeLateJoiner(second, MONDAY, LeagueTier.SILVER, 2);

        assertThat(again.id()).isEqualTo(placed.id());
        assertThat(sameCohort.id()).isEqualTo(placed.id());
        Long third = student(true);
        assertThat(store.placeLateJoiner(third, MONDAY, LeagueTier.SILVER, 2).id()).isNotEqualTo(placed.id());
    }

    @Test
    void unplacedWithXpFindsOnlyEligibleStudentsWithoutACohort() {
        Long placed = student(true);
        Long waiting = student(true);
        Long noXp = student(true);
        store.createCohort(MONDAY, LeagueTier.BRONZE, List.of(placed));
        xp(placed, MONDAY, 10);
        xp(waiting, MONDAY, 10);
        xp(noXp, MONDAY, 0);

        assertThat(store.unplacedWithXp(MONDAY, MONDAY, MONDAY.plusDays(6))).containsExactly(waiting);
    }

    /**
     * Forty students arrive at the same moment; cohorts hold ten. The advisory lock must keep every student in
     * exactly one cohort and no cohort over its size, with no duplicate cohorts created by the race.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentLateJoinersNeverOverfillOrDuplicateCohorts() throws Exception {
        List<Long> users = new ArrayList<>();
        for (int i = 0; i < 40; i++) users.add(student(true));
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<CohortRef>> tasks = users.stream()
                    .<Callable<CohortRef>>map(id -> () -> store.placeLateJoiner(id, MONDAY, LeagueTier.GOLD, 10)).toList();
            for (Future<CohortRef> future : pool.invokeAll(tasks)) future.get();
        } finally {
            pool.shutdownNow();
        }

        List<Integer> sizes = jdbc.queryForList("""
                SELECT count(m.user_id) FROM league_cohorts c JOIN league_members m ON m.cohort_id = c.id
                WHERE c.week_start = ? GROUP BY c.id
                """, Integer.class, MONDAY);
        assertThat(sizes).hasSize(4).allMatch(size -> size == 10);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT user_id) FROM league_members WHERE week_start = ?",
                Integer.class, MONDAY)).isEqualTo(40);
        jdbc.update("DELETE FROM users WHERE email LIKE ?", EMAIL_PREFIX + "%");
    }

    @Test
    void lastResultReturnsTheMostRecentSettledWeek() {
        Long id = student(true);
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, List.of(id));
        xp(id, PREVIOUS_MONDAY, 100);
        service().runDaily(MONDAY);

        var last = store.lastResult(id, MONDAY).orElseThrow();

        assertThat(last.weekStart()).isEqualTo(PREVIOUS_MONDAY);
        assertThat(last.tier()).isEqualTo(LeagueTier.SILVER);
        assertThat(last.xp()).isEqualTo(100L);
        assertThat(store.lastResult(id, PREVIOUS_MONDAY)).isEmpty();
        assertThat(LocalDateTime.now()).isNotNull();
    }
}
