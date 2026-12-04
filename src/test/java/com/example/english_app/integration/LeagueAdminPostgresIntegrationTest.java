package com.example.english_app.integration;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.repository.league.LeagueAdminStore;
import com.example.english_app.repository.league.LeagueAdminStore.CohortAggregate;
import com.example.english_app.repository.league.LeagueAdminStore.CohortPageRows;
import com.example.english_app.repository.league.LeagueAdminStore.MemberRow;
import com.example.english_app.repository.league.LeagueStore;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The admin league queries against a real database: weeks, cohorts, members, search and history. */
@DataJpaTest
@Import({LeagueStore.class, LeagueAdminStore.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LeagueAdminPostgresIntegrationTest {

    private static final LocalDate MONDAY = LocalDate.of(2093, 1, 1)
            .with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusWeeks(1);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LeagueStore store;
    @Autowired private LeagueAdminStore adminStore;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM league_cohorts WHERE week_start >= ?", PREVIOUS_MONDAY);
        jdbc.update("DELETE FROM student_daily_activity WHERE activity_date >= ?", PREVIOUS_MONDAY);
    }

    private Long student(String name, boolean visible, boolean active) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                                   leaderboard_visible, created_at, updated_at)
                VALUES (?, 'x', ?, 'STUDENT', 'LOCAL', 'vi', ?, ?, now(), now()) RETURNING id
                """, Long.class, "it-ladmin-" + UUID.randomUUID() + "@example.test", name, active, visible);
    }

    private void xp(Long userId, LocalDate date, int xp) {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                                                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, 1, ?, ?)
                """, userId, date, xp, date.atTime(9, 0));
    }

    private long cohortId(Long userId, LocalDate week) {
        return store.cohortOf(userId, week).orElseThrow().id();
    }

    @Test
    void cohortNumbersAreStablePerWeekAndTierAndPagesReportTheTotal() {
        List<Long> first = List.of(student("A", true, true));
        List<Long> second = List.of(student("B", true, true));
        List<Long> third = List.of(student("C", true, true));
        store.createCohort(MONDAY, LeagueTier.SILVER, first);
        store.createCohort(MONDAY, LeagueTier.GOLD, List.of(student("G", true, true)));
        store.createCohort(MONDAY, LeagueTier.SILVER, second);
        store.createCohort(MONDAY, LeagueTier.SILVER, third);

        CohortPageRows page = adminStore.cohorts(MONDAY, LeagueTier.SILVER, 2, 0);
        CohortPageRows rest = adminStore.cohorts(MONDAY, LeagueTier.SILVER, 2, 2);

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.rows()).extracting(r -> r.number()).containsExactly(1, 2);
        assertThat(rest.rows()).extracting(r -> r.number()).containsExactly(3);
        assertThat(adminStore.cohort(cohortId(third.getFirst(), MONDAY)).orElseThrow().number()).isEqualTo(3);
        assertThat(adminStore.cohort(cohortId(first.getFirst(), MONDAY)).orElseThrow().number()).isEqualTo(1);
        assertThat(adminStore.cohorts(MONDAY, LeagueTier.DIAMOND, 20, 0).rows()).isEmpty();
    }

    @Test
    void aggregatesCountLiveXpForAnOpenWeekAndFrozenXpOnceSettled() {
        Long a = student("A", true, true);
        Long b = student("B", true, true);
        store.createCohort(MONDAY, LeagueTier.SILVER, List.of(a, b));
        xp(a, MONDAY, 100);
        xp(b, MONDAY.plusDays(1), 40);
        long open = cohortId(a, MONDAY);

        Map<Long, CohortAggregate> live = adminStore.aggregates(MONDAY, List.of(open));

        assertThat(live.get(open)).isEqualTo(new CohortAggregate(2, 140, 100, 0, 0));

        Long c = student("C", true, true);
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, List.of(c));
        jdbc.update("UPDATE league_members SET final_rank = 1, final_xp = 777, outcome = 'PROMOTED' WHERE user_id = ?", c);
        xp(c, PREVIOUS_MONDAY, 5);
        long settled = cohortId(c, PREVIOUS_MONDAY);

        assertThat(adminStore.aggregates(PREVIOUS_MONDAY, List.of(settled)).get(settled))
                .isEqualTo(new CohortAggregate(1, 777, 777, 1, 0));
        assertThat(adminStore.aggregates(MONDAY, List.of())).isEmpty();
    }

    @Test
    void membersIncludeEveryoneWithTheirEligibilityFlags() {
        Long active = student("Active", true, true);
        Long hidden = student("Hidden", false, true);
        Long excluded = student("Excluded", true, true);
        Long locked = student("Locked", true, false);
        store.createCohort(MONDAY, LeagueTier.BRONZE, List.of(active, hidden, excluded, locked));
        jdbc.update("INSERT INTO leaderboard_exclusions (user_id, reason) VALUES (?, 'test')", excluded);
        xp(active, MONDAY, 30);
        xp(excluded, MONDAY, 900);

        List<MemberRow> rows = adminStore.members(cohortId(active, MONDAY), MONDAY, MONDAY.plusDays(6));

        assertThat(rows).hasSize(4);
        assertThat(rows).filteredOn(r -> r.userId() == active).singleElement().satisfies(r -> {
            assertThat(r.xp()).isEqualTo(30);
            assertThat(r.active() && r.visible() && !r.excluded()).isTrue();
        });
        assertThat(rows).filteredOn(r -> r.userId() == hidden).singleElement().satisfies(r -> assertThat(r.visible()).isFalse());
        assertThat(rows).filteredOn(r -> r.userId() == excluded).singleElement().satisfies(r -> {
            assertThat(r.excluded()).isTrue();
            assertThat(r.xp()).isEqualTo(900);
        });
        assertThat(rows).filteredOn(r -> r.userId() == locked).singleElement().satisfies(r -> assertThat(r.active()).isFalse());
    }

    @Test
    void weeksListNewestFirstWithSettledFlagAndMemberCount() {
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, List.of(student("P", true, true), student("Q", true, true)));
        jdbc.update("UPDATE league_cohorts SET status = 'FINALIZED' WHERE week_start = ?", PREVIOUS_MONDAY);
        store.createCohort(MONDAY, LeagueTier.SILVER, List.of(student("R", true, true)));

        var weeks = adminStore.weeks(1000).stream()
                .filter(w -> w.weekStart().equals(MONDAY) || w.weekStart().equals(PREVIOUS_MONDAY)).toList();

        assertThat(weeks).extracting(w -> w.weekStart()).containsExactly(MONDAY, PREVIOUS_MONDAY);
        assertThat(weeks.get(0).settled()).isFalse();
        assertThat(weeks.get(0).members()).isEqualTo(1);
        assertThat(weeks.get(1).settled()).isTrue();
        assertThat(weeks.get(1).members()).isEqualTo(2);
        assertThat(adminStore.isSettled(PREVIOUS_MONDAY)).isTrue();
        assertThat(adminStore.isSettled(MONDAY)).isFalse();
        assertThat(adminStore.isSettled(MONDAY.plusWeeks(40))).isFalse();
    }

    @Test
    void tiersCountOutcomesOfASettledWeek() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 4; i++) ids.add(student("T" + i, true, true));
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, ids);
        String[] outcomes = {"PROMOTED", "STAY", "STAY", "DEMOTED"};
        for (int i = 0; i < 4; i++) {
            jdbc.update("UPDATE league_members SET outcome = ?, final_rank = ?, final_xp = 10 WHERE user_id = ?", outcomes[i], i + 1, ids.get(i));
        }

        var silver = adminStore.tiers(PREVIOUS_MONDAY).stream().filter(t -> t.tier() == LeagueTier.SILVER).findFirst().orElseThrow();

        assertThat(silver.members()).isEqualTo(4);
        assertThat(silver.promoted()).isEqualTo(1);
        assertThat(silver.demoted()).isEqualTo(1);
        assertThat(silver.kept()).isEqualTo(2);
    }

    @Test
    void searchFindsByNameOrEmailTreatsWildcardsLiterallyAndShowsTheCurrentCohort() {
        Long placed = student("Zed Wildcard%", true, true);
        Long waiting = student("Zed Plain", true, true);
        store.createCohort(MONDAY, LeagueTier.GOLD, List.of(placed));
        jdbc.update("INSERT INTO league_user_tiers (user_id, tier) VALUES (?, 3)", placed);

        var byName = adminStore.searchStudents("zed", MONDAY, 20);
        var literalPercent = adminStore.searchStudents("%", MONDAY, 20);

        assertThat(byName).extracting(h -> h.student().userId()).contains(placed, waiting);
        assertThat(literalPercent).extracting(h -> h.student().userId()).containsExactly(placed);
        var hit = byName.stream().filter(h -> h.student().userId() == placed).findFirst().orElseThrow();
        assertThat(hit.tier()).isEqualTo(LeagueTier.GOLD);
        assertThat(hit.cohortId()).isEqualTo(cohortId(placed, MONDAY));
        assertThat(hit.cohortNumber()).isEqualTo(1);
        var idle = byName.stream().filter(h -> h.student().userId() == waiting).findFirst().orElseThrow();
        assertThat(idle.tier()).isEqualTo(LeagueTier.BRONZE);
        assertThat(idle.cohortId()).isNull();
        assertThat(adminStore.searchStudents("no-such-student-xyz", MONDAY, 20)).isEmpty();
    }

    @Test
    void historyListsSettledWeeksNewestFirstAndSkipsTheOpenOne() {
        Long id = student("History", true, true);
        store.createCohort(PREVIOUS_MONDAY.minusWeeks(1), LeagueTier.BRONZE, List.of(id));
        store.createCohort(PREVIOUS_MONDAY, LeagueTier.SILVER, List.of(id));
        store.createCohort(MONDAY, LeagueTier.GOLD, List.of(id));
        jdbc.update("UPDATE league_members SET outcome = 'PROMOTED', final_rank = 2, final_xp = 300 WHERE user_id = ? AND week_start = ?",
                id, PREVIOUS_MONDAY.minusWeeks(1));
        jdbc.update("UPDATE league_members SET outcome = 'STAY', final_rank = 9, final_xp = 120 WHERE user_id = ? AND week_start = ?",
                id, PREVIOUS_MONDAY);

        var history = adminStore.history(id, 52);

        assertThat(history).extracting(h -> h.weekStart()).containsExactly(PREVIOUS_MONDAY, PREVIOUS_MONDAY.minusWeeks(1));
        assertThat(history.get(0).tier()).isEqualTo(LeagueTier.SILVER);
        assertThat(history.get(0).rank()).isEqualTo(9);
        assertThat(history.get(1).outcome()).isEqualTo("PROMOTED");
        assertThat(history.get(1).xp()).isEqualTo(300);
    }

    @Test
    void studentLookupIgnoresNonStudents() {
        Long teacher = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Teacher', 'TEACHER', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-ladmin-t-" + UUID.randomUUID() + "@example.test");
        Long student = student("Real", true, true);

        assertThat(adminStore.student(teacher)).isEmpty();
        assertThat(adminStore.student(student)).isPresent();
    }
}
