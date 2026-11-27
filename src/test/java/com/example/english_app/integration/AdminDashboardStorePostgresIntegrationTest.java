package com.example.english_app.integration;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.StatsGranularity;
import com.example.english_app.repository.admin.AdminDashboardStore;
import com.example.english_app.repository.admin.AdminDashboardStore.ActiveLearners;
import com.example.english_app.repository.admin.AdminDashboardStore.CountPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.MoneyPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.PlanRevenue;
import com.example.english_app.repository.admin.AdminDashboardStore.Sample;
import com.example.english_app.repository.admin.AdminDashboardStore.SignupPoint;
import com.example.english_app.repository.admin.AdminDashboardStore.TeacherWorkload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The admin dashboard's native SQL against real PostgreSQL. Series use dates in 2031 so rows seeded by migrations do
 * not interfere; snapshot counts are compared before and after inserting.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AdminDashboardStore.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AdminDashboardStorePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime MARCH = LocalDate.of(2031, 3, 1).atStartOfDay();
    private static final LocalDateTime APRIL = LocalDate.of(2031, 4, 1).atStartOfDay();

    @Autowired private AdminDashboardStore store;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void signupsAreGroupedIntoMondayWeeksAndSplitByStudents() {
        user("STUDENT", true, LocalDateTime.of(2031, 3, 4, 9, 0));
        user("TEACHER", true, LocalDateTime.of(2031, 3, 9, 23, 59));
        user("STUDENT", true, LocalDateTime.of(2031, 3, 10, 0, 0));

        List<SignupPoint> weeks = store.signupSeries(StatsGranularity.WEEK, MARCH, APRIL);

        assertThat(weeks).extracting(SignupPoint::bucket, SignupPoint::total, SignupPoint::students).containsExactly(
                tuple(LocalDate.of(2031, 3, 3), 2L, 1L),
                tuple(LocalDate.of(2031, 3, 10), 1L, 1L));
    }

    @Test
    void activeLearnersAreDistinctAndAnXpOnlyDayDoesNotCount() {
        Long studied = user("STUDENT", true, MARCH);
        Long xpOnly = user("STUDENT", true, MARCH);
        activity(studied, LocalDate.of(2031, 3, 4), 2);
        activity(studied, LocalDate.of(2031, 3, 20), 1);
        activity(xpOnly, LocalDate.of(2031, 3, 5), 0);

        List<CountPoint> months = store.activeLearnerSeries(StatsGranularity.MONTH,
                MARCH.toLocalDate(), APRIL.toLocalDate());

        assertThat(months).extracting(CountPoint::bucket, CountPoint::total)
                .containsExactly(tuple(LocalDate.of(2031, 3, 1), 1L));
        assertThat(store.activeLearners(MARCH.toLocalDate(), APRIL.toLocalDate())).isEqualTo(1);
    }

    @Test
    void revenueCountsProductionOrdersOnTheDayPaidAndRefundsOnTheDayRefunded() {
        Long learner = user("STUDENT", true, MARCH);
        Long subscription = storeSubscription(learner, "ACTIVE", "PRODUCTION");
        order(subscription, learner, "PREMIUM", "99000", "PRODUCTION", LocalDateTime.of(2031, 3, 2, 8, 0),
                LocalDateTime.of(2031, 3, 5, 8, 0));
        order(subscription, learner, "PRO_MAX", "199000", "PRODUCTION", LocalDateTime.of(2031, 3, 2, 20, 0), null);
        order(subscription, learner, "PREMIUM", "99000", "SANDBOX", LocalDateTime.of(2031, 3, 2, 9, 0), null);

        List<MoneyPoint> paid = store.purchaseSeries(StatsGranularity.DAY, MARCH, APRIL);
        List<MoneyPoint> refunded = store.refundSeries(StatsGranularity.DAY, MARCH, APRIL);
        List<PlanRevenue> byPlan = store.purchasesByPlan(MARCH, APRIL);

        assertThat(paid).singleElement().satisfies(point -> {
            assertThat(point.bucket()).isEqualTo(LocalDate.of(2031, 3, 2));
            assertThat(point.count()).isEqualTo(2);
            assertThat(point.amount()).isEqualByComparingTo("298000");
        });
        assertThat(refunded).singleElement().satisfies(point -> {
            assertThat(point.bucket()).isEqualTo(LocalDate.of(2031, 3, 5));
            assertThat(point.amount()).isEqualByComparingTo("99000");
        });
        assertThat(byPlan).extracting(PlanRevenue::plan, PlanRevenue::orders)
                .containsExactlyInAnyOrder(tuple(PlanName.PREMIUM, 1L), tuple(PlanName.PRO_MAX, 1L));
    }

    @Test
    void openCoursesOfALockedTeacherAndWithoutDatesAreReportedNewestFirst() {
        long unavailableBefore = store.openCoursesWithUnavailableTeacher(3).total();
        long unscheduledBefore = store.openCoursesWithoutSchedule(3).total();
        Long locked = user("TEACHER", false, MARCH);
        course(locked, "IT locked old", "IN_PROGRESS", true, true);
        course(locked, "IT locked new", "ENROLLING", true, true);
        course(locked, "IT locked ended", "ENDED", true, true);
        course(locked, "IT locked off", "IN_PROGRESS", false, true);
        Long teacher = user("TEACHER", true, MARCH);
        course(teacher, "IT no dates", "ENROLLING", true, false);

        Sample unavailable = store.openCoursesWithUnavailableTeacher(1);
        Sample unscheduled = store.openCoursesWithoutSchedule(3);

        assertThat(unavailable.total()).isEqualTo(unavailableBefore + 2);
        assertThat(unavailable.names()).containsExactly("IT locked new");
        assertThat(unscheduled.total()).isEqualTo(unscheduledBefore + 1);
        assertThat(unscheduled.names()).contains("IT no dates");
    }

    @Test
    void teacherWorkloadCountsOpenCoursesAndTheirActiveStudents() {
        Long teacher = user("TEACHER", true, MARCH);
        Long open = course(teacher, "IT open", "IN_PROGRESS", true, true);
        Long ended = course(teacher, "IT ended", "ENDED", true, true);
        for (int i = 0; i < 40; i++) {
            enroll(open, user("STUDENT", true, MARCH), "ACTIVE");
        }
        enroll(open, user("STUDENT", true, MARCH), "INACTIVE");
        enroll(ended, user("STUDENT", true, MARCH), "ACTIVE");

        List<TeacherWorkload> top = store.teacherWorkloads(50);

        assertThat(top).filteredOn(w -> w.teacherId() == teacher).singleElement().satisfies(w -> {
            assertThat(w.openCourses()).isEqualTo(1);
            assertThat(w.totalCourses()).isEqualTo(2);
            assertThat(w.activeStudents()).isEqualTo(40);
        });
    }

    @Test
    void onlyPendingRequestsOlderThanTheLimitAreOverdue() {
        long pendingBefore = store.pendingEnrollmentRequests();
        long overdueBefore = store.overdueEnrollmentRequests(48);
        Long course = course(user("TEACHER", true, MARCH), "IT requests", "ENROLLING", true, true);
        request(course, "PENDING", "now() - interval '49 hours'");
        request(course, "PENDING", "now() - interval '47 hours'");
        request(course, "REJECTED", "now() - interval '100 hours'");

        assertThat(store.pendingEnrollmentRequests()).isEqualTo(pendingBefore + 2);
        assertThat(store.overdueEnrollmentRequests(48)).isEqualTo(overdueBefore + 1);
    }

    @Test
    void paymentIssuesAreProductionSubscriptionsInGraceOrOnHold() {
        long before = store.subscriptionsWithPaymentIssue();
        Long learner = user("STUDENT", true, MARCH);
        storeSubscription(learner, "IN_GRACE_PERIOD", "PRODUCTION");
        storeSubscription(learner, "ON_HOLD", "PRODUCTION");
        storeSubscription(learner, "ON_HOLD", "SANDBOX");
        storeSubscription(learner, "ACTIVE", "PRODUCTION");

        assertThat(store.subscriptionsWithPaymentIssue()).isEqualTo(before + 2);
    }

    @Test
    void contentAndQuestionCountsRunOnTheRealSchema() {
        assertThat(store.contentCounts()).isNotNull();
        assertThat(store.activeQuestionCells()).allSatisfy(cell -> assertThat(cell.active()).isPositive());
        assertThat(store.courseStatusCounts()).allSatisfy(row -> assertThat(row.total()).isPositive());
    }

    @Test
    void activeLearnersCountStudyDaysInTheDayWeekAndMonthEndingOnIt() {
        Long today = user("STUDENT", true, MARCH);
        Long thisWeek = user("STUDENT", true, MARCH);
        Long thisMonth = user("STUDENT", true, MARCH);
        Long xpOnly = user("STUDENT", true, MARCH);
        LocalDate day = LocalDate.of(2031, 3, 31);
        activity(today, day, 1);
        activity(today, day.minusDays(1), 1);
        activity(thisWeek, day.minusDays(6), 1);
        activity(thisMonth, day.minusDays(29), 1);
        activity(thisMonth, day.minusDays(30), 1);
        activity(xpOnly, day, 0);

        ActiveLearners learners = store.activeLearners(day);

        assertThat(learners.day()).isEqualTo(1);
        assertThat(learners.week()).isEqualTo(2);
        assertThat(learners.month()).isEqualTo(3);
    }

    @Test
    void lowScoringExercisesNeedEnoughAttemptsInTheRangeAndComeLowestFirst() {
        Long hard = exercise("IT hard", "PUBLISHED");
        Long harder = exercise("IT harder", "PUBLISHED");
        Long easy = exercise("IT easy", "PUBLISHED");
        Long rare = exercise("IT rare", "PUBLISHED");
        Long draft = exercise("IT draft", "DRAFT");
        LocalDateTime inRange = LocalDateTime.of(2031, 3, 10, 9, 0);
        for (int i = 0; i < 5; i++) {
            attempt(hard, 40, inRange);
            attempt(harder, 20, inRange);
            attempt(easy, 90, inRange);
            attempt(draft, 10, inRange);
            attempt(hard, 0, LocalDateTime.of(2031, 4, 2, 9, 0));
        }
        attempt(rare, 5, inRange);

        Sample low = store.lowScoringExercises(MARCH, APRIL, 5, 50, 1);

        assertThat(low.total()).isEqualTo(2);
        assertThat(low.names()).containsExactly("IT harder");
    }

    @Test
    void aJobWaitingOrRunningSinceBeforeTheCutoffIsStuckButAScheduledRetryIsNot() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(30);
        long before = store.stuckJobs(cutoff);
        Long learner = user("STUDENT", true, MARCH);
        failedJob(learner, "PENDING", LocalDateTime.now().minusHours(2));
        failedJob(learner, "PENDING", LocalDateTime.now());
        failedJob(learner, "DEAD", LocalDateTime.now().minusDays(3));
        outbox(learner, "PENDING", LocalDateTime.now().minusHours(1), null);
        outbox(learner, "PENDING", LocalDateTime.now().plusMinutes(10), null);
        outbox(learner, "PROCESSING", LocalDateTime.now().minusHours(1), LocalDateTime.now().minusHours(1));
        outbox(learner, "SENT", LocalDateTime.now().minusDays(1), null);

        assertThat(store.stuckJobs(cutoff)).isEqualTo(before + 3);
    }

    private Long user(String role, boolean active, LocalDateTime createdAt) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT dashboard', ?, 'LOCAL', 'vi', ?, ?, ?)
                RETURNING id
                """, Long.class, "it-dashboard-" + UUID.randomUUID() + "@example.test", role, active,
                createdAt, createdAt);
    }

    private Long course(Long teacher, String name, String status, boolean active, boolean scheduled) {
        return jdbc.queryForObject("""
                INSERT INTO courses (name, teacher_id, is_active, required_plan, status, start_date, end_date,
                    created_at)
                VALUES (?, ?, ?, 'PREMIUM', ?, ?, ?, now()) RETURNING id
                """, Long.class, name, teacher, active, status,
                scheduled ? LocalDate.of(2031, 1, 1) : null, scheduled ? LocalDate.of(2031, 6, 30) : null);
    }

    private void enroll(Long course, Long student, String status) {
        jdbc.update("INSERT INTO course_students (course_id, student_id, status, joined_at) VALUES (?, ?, ?, now())",
                course, student, status);
    }

    private void request(Long course, String status, String createdAt) {
        jdbc.update("INSERT INTO enrollment_requests (course_id, student_id, status, created_at) VALUES (?, ?, ?, "
                + createdAt + ")", course, user("STUDENT", true, MARCH), status);
    }

    private void activity(Long student, LocalDate day, int sessions) {
        jdbc.update("""
                INSERT INTO student_daily_activity (student_id, activity_date, measured_seconds, estimated_seconds,
                    activity_count, xp_earned, updated_at)
                VALUES (?, ?, 0, 0, ?, 10, now())
                """, student, day, sessions);
    }

    private Long storeSubscription(Long learner, String state, String environment) {
        return jdbc.queryForObject("""
                INSERT INTO store_subscriptions (user_id, plan_id, store, product_id, store_reference, state,
                    environment)
                VALUES (?, (SELECT id FROM subscription_plans WHERE name = 'PREMIUM'), 'GOOGLE', 'premium', ?,
                    ?, ?)
                RETURNING id
                """, Long.class, learner, UUID.randomUUID().toString(), state, environment);
    }

    private void order(Long subscription, Long learner, String plan, String amount, String environment,
                       LocalDateTime purchasedAt, LocalDateTime refundedAt) {
        jdbc.update("""
                INSERT INTO store_orders (store_subscription_id, user_id, plan_id, order_id, kind, amount,
                    environment, purchased_at, refunded_at)
                VALUES (?, ?, (SELECT id FROM subscription_plans WHERE name = ?), ?, 'NEW', ?, ?, ?, ?)
                """, subscription, learner, plan, UUID.randomUUID().toString(), new BigDecimal(amount), environment,
                purchasedAt, refundedAt);
    }

    private Long exercise(String title, String status) {
        return jdbc.queryForObject("""
                INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, passage, status, origin,
                    published_at, created_at, updated_at)
                VALUES ('READING', 'A2', (SELECT MIN(id) FROM topics), ?, 'IT passage', ?, 'MANUAL', ?, now(), now())
                RETURNING id
                """, Long.class, title, status, "PUBLISHED".equals(status) ? MARCH : null);
    }

    private void attempt(Long exercise, int score, LocalDateTime submittedAt) {
        jdbc.update("""
                INSERT INTO skill_exercise_attempts (exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, correct_count, total_count, score)
                VALUES (?, ?, 1, 'SUBMITTED', ?, ?, 1, 4, ?)
                """, exercise, user("STUDENT", true, MARCH), submittedAt, submittedAt, score);
    }

    private void failedJob(Long student, String status, LocalDateTime createdAt) {
        jdbc.update("""
                INSERT INTO failed_jobs (student_id, payload_json, status, created_at)
                VALUES (?, CAST('{}' AS jsonb), ?, ?)
                """, student, status, createdAt);
    }

    private void outbox(Long recipient, String status, LocalDateTime availableAt, LocalDateTime lockedAt) {
        jdbc.update("""
                INSERT INTO notification_outbox (idempotency_key, recipient_id, notification_type, title, status,
                    available_at, locked_at)
                VALUES (?, ?, 'SYSTEM', 'IT', ?, ?, ?)
                """, UUID.randomUUID().toString(), recipient, status, availableAt, lockedAt);
    }
}
