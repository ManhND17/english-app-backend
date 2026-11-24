package com.example.english_app.integration;

import com.example.english_app.repository.admin.AdminEngagementStore;
import com.example.english_app.repository.admin.AdminEngagementStore.ActiveWindows;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortSize;
import com.example.english_app.repository.admin.AdminEngagementStore.CohortWeek;
import com.example.english_app.repository.admin.AdminEngagementStore.Funnel;
import com.example.english_app.repository.admin.AdminEngagementStore.StreakBands;
import com.example.english_app.repository.admin.AdminEngagementStore.StudyTotals;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The engagement SQL against real PostgreSQL; dates are in 2031 so rows seeded by migrations do not interfere. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AdminEngagementStore.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AdminEngagementStorePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDate MAR_03 = LocalDate.of(2031, 3, 3);
    private static final LocalDate MAR_10 = LocalDate.of(2031, 3, 10);
    private static final LocalDateTime FROM = MAR_03.atStartOfDay();
    private static final LocalDateTime UNTIL = LocalDate.of(2031, 3, 17).atStartOfDay();

    @Autowired private AdminEngagementStore store;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void cohortsCountEachLearnerOncePerWeekAndIgnoreXpOnlyDays() {
        Long early = student(LocalDateTime.of(2031, 3, 4, 10, 0));
        student(LocalDateTime.of(2031, 3, 6, 10, 0));
        Long late = student(LocalDateTime.of(2031, 3, 11, 10, 0));
        activity(early, LocalDate.of(2031, 3, 5), 1);
        activity(early, LocalDate.of(2031, 3, 12), 2);
        activity(early, LocalDate.of(2031, 3, 13), 1);
        activity(early, LocalDate.of(2031, 3, 20), 0);
        activity(late, LocalDate.of(2031, 3, 11), 1);

        assertThat(store.cohortSizes(FROM, UNTIL)).extracting(CohortSize::week, CohortSize::learners)
                .containsExactlyInAnyOrder(tuple(MAR_03, 2L), tuple(MAR_10, 1L));
        assertThat(store.cohortWeeks(FROM, UNTIL, 4))
                .extracting(CohortWeek::week, CohortWeek::weekOffset, CohortWeek::learners)
                .containsExactlyInAnyOrder(tuple(MAR_03, 0, 1L), tuple(MAR_03, 1, 1L), tuple(MAR_10, 0, 1L));
        // Weeks past the followed window are left out.
        assertThat(store.cohortWeeks(FROM, UNTIL, 1)).extracting(CohortWeek::weekOffset).containsOnly(0);
    }

    @Test
    void activeWindowsEndOnTheGivenDay() {
        Long a = student(FROM);
        Long b = student(FROM);
        Long c = student(FROM);
        LocalDate day = LocalDate.of(2031, 3, 31);
        activity(a, day, 1);
        activity(a, day.minusDays(1), 1);
        activity(b, day.minusDays(6), 1);
        activity(c, day.minusDays(29), 1);
        activity(c, day.minusDays(30), 1);
        activity(b, day, 0);

        ActiveWindows windows = store.activeWindows(day);

        assertThat(windows.day()).isEqualTo(1);
        assertThat(windows.week()).isEqualTo(2);
        assertThat(windows.month()).isEqualTo(3);
        assertThat(windows.monthLearnerDays()).isEqualTo(4);
    }

    @Test
    void aLapsedLearnerStudiedBeforeButNotInTheRecentWindow() {
        Long lapsed = student(FROM);
        Long kept = student(FROM);
        activity(lapsed, LocalDate.of(2031, 3, 5), 1);
        activity(kept, LocalDate.of(2031, 3, 5), 1);
        activity(kept, LocalDate.of(2031, 4, 10), 1);

        assertThat(store.lapsedLearners(LocalDate.of(2031, 3, 1), LocalDate.of(2031, 4, 1),
                LocalDate.of(2031, 4, 30))).isEqualTo(1);
    }

    @Test
    void studyTotalsAddMeasuredAndEstimatedSeconds() {
        Long learner = student(FROM);
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 600, 300, 2, 0, now()), (?, ?, 120, 0, 1, 0, now())
                """, learner, LocalDate.of(2031, 3, 4), learner, LocalDate.of(2031, 3, 5));

        StudyTotals totals = store.studyTotals(MAR_03, MAR_10);

        assertThat(totals.learners()).isEqualTo(1);
        assertThat(totals.learnerDays()).isEqualTo(2);
        assertThat(totals.seconds()).isEqualTo(1020);
    }

    @Test
    void funnelFollowsLearnersWhoSignedUpInTheRange() {
        Long done = student(LocalDateTime.of(2031, 3, 4, 8, 0));
        onboarding(done, true, false, true);
        activity(done, LocalDate.of(2031, 3, 5), 1);
        paidOrder(done, "PRODUCTION");
        Long skipped = student(LocalDateTime.of(2031, 3, 5, 8, 0));
        onboarding(skipped, false, true, false);
        Long tester = student(LocalDateTime.of(2031, 3, 6, 8, 0));
        activity(tester, LocalDate.of(2031, 3, 6), 1);
        paidOrder(tester, "SANDBOX");
        student(LocalDateTime.of(2031, 3, 20, 8, 0));

        Funnel funnel = store.funnel(FROM, UNTIL);

        assertThat(funnel.signups()).isEqualTo(3);
        assertThat(funnel.placementDone()).isEqualTo(1);
        assertThat(funnel.placementSkipped()).isEqualTo(1);
        assertThat(funnel.onboarded()).isEqualTo(1);
        assertThat(funnel.studied()).isEqualTo(2);
        assertThat(funnel.paid()).isEqualTo(1);
    }

    @Test
    void aStreakWhoseLastDayIsBeforeYesterdayIsBroken() {
        LocalDate today = LocalDate.of(2031, 3, 31);
        StreakBands before = store.streakBands(today);
        stats(student(FROM), 5, today);
        stats(student(FROM), 40, today.minusDays(1));
        stats(student(FROM), 10, today.minusDays(2));
        student(FROM);

        StreakBands after = store.streakBands(today);

        assertThat(after.none() - before.none()).isEqualTo(2);
        assertThat(after.threeToSix() - before.threeToSix()).isEqualTo(1);
        assertThat(after.monthOrMore() - before.monthOrMore()).isEqualTo(1);
        assertThat(after.oneToFourWeeks()).isEqualTo(before.oneToFourWeeks());
    }

    @Test
    void deletionRequestsAreCountedOnTheDayRequested() {
        long before = store.deletionRequests(FROM, UNTIL);
        jdbc.update("INSERT INTO account_deletion_requests (user_id, requested_at) VALUES (?, ?), (?, ?)",
                student(FROM), LocalDateTime.of(2031, 3, 8, 12, 0), student(FROM), LocalDateTime.of(2031, 3, 20, 12, 0));

        assertThat(store.deletionRequests(FROM, UNTIL)).isEqualTo(before + 1);
    }

    private Long student(LocalDateTime createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT engagement', 'STUDENT', 'LOCAL', 'vi', true, ?, ?)
                RETURNING id
                """, Long.class, "it-engagement-" + UUID.randomUUID() + "@example.test", createdAt, createdAt);
    }

    private void activity(Long student, LocalDate day, int sessions) {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, ?, 10, now())
                """, student, day, sessions);
    }

    private void onboarding(Long student, boolean placementDone, boolean placementSkipped, boolean completed) {
        jdbc.update("""
                INSERT INTO student_onboarding (student_id, placement_completed_at, is_placement_skipped,
                    onboarding_completed)
                VALUES (?, ?, ?, ?)
                """, student, placementDone ? LocalDateTime.of(2031, 3, 4, 9, 0) : null, placementSkipped, completed);
        jdbc.update("UPDATE users SET onboarding_completed = ? WHERE id = ?", completed, student);
    }

    private void paidOrder(Long learner, String environment) {
        Long subscription = jdbc.queryForObject("""
                INSERT INTO store_subscriptions (user_id, plan_id, store, product_id, store_reference, state,
                    environment)
                VALUES (?, (SELECT id FROM subscription_plans WHERE name = 'PREMIUM'), 'GOOGLE', 'premium', ?,
                    'ACTIVE', ?)
                RETURNING id
                """, Long.class, learner, UUID.randomUUID().toString(), environment);
        jdbc.update("""
                INSERT INTO store_orders (store_subscription_id, user_id, plan_id, order_id, kind, amount,
                    environment, purchased_at)
                VALUES (?, ?, (SELECT id FROM subscription_plans WHERE name = 'PREMIUM'), ?, 'NEW', 99000, ?, ?)
                """, subscription, learner, UUID.randomUUID().toString(), environment, LocalDateTime.of(2031, 3, 7, 9, 0));
    }

    private void stats(Long student, int streak, LocalDate lastActivity) {
        jdbc.update("""
                INSERT INTO student_stats (student_id, current_streak, longest_streak, streak_freeze_count,
                    last_activity_date, total_study_minutes, total_xp, updated_at)
                VALUES (?, ?, ?, 0, ?, 0, 0, now())
                """, student, streak, streak, lastActivity);
    }
}
