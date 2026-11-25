package com.example.english_app.integration;

import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.SubscriptionStatus;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.AssignmentSubmissionRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.notification.NotificationOutboxRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The queries behind class notifications and the student's assignment lists, against real PostgreSQL: the atomic
 * outbox insert, the plan filter, the active-students-only submission list and the reminder job's lookups.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class ClassroomNotificationPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 24, 9, 0);

    @Autowired private NotificationOutboxRepository outbox;
    @Autowired private AssignmentRepository assignments;
    @Autowired private AssignmentSubmissionRepository submissions;
    @Autowired private CourseStudentRepository courseStudents;
    @Autowired private StudentStatRepository stats;
    @Autowired private UserSubscriptionRepository subscriptions;
    @Autowired private JdbcTemplate jdbc;

    private Long teacher;
    private Long active;
    private Long gone;

    @BeforeEach
    void setUp() {
        teacher = user("TEACHER");
        active = user("STUDENT");
        gone = user("STUDENT");
    }

    @Test
    void outboxInsertQueuesAKeyOnceWithItsTarget() {
        assertThat(outbox.insertIfAbsent("it-key", active, "SYSTEM", "Title", "Body", "{\"route\":\"ROADMAP\"}", NOW))
                .isEqualTo(1);
        assertThat(outbox.insertIfAbsent("it-key", active, "SYSTEM", "Again", "Body", null, NOW)).isZero();
        assertThat(outbox.insertIfAbsent("it-key-no-target", active, "SYSTEM", "Title", null, null, NOW)).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT target->>'route' FROM notification_outbox WHERE idempotency_key = 'it-key'",
                String.class)).isEqualTo("ROADMAP");
        assertThat(jdbc.queryForObject("SELECT title FROM notification_outbox WHERE idempotency_key = 'it-key'",
                String.class)).isEqualTo("Title");
    }

    @Test
    void studentListsOnlyShowCoursesTheirPlanOpens() {
        Long basic = course("BASIC");
        Long premium = course("PREMIUM");
        enroll(basic, active, "ACTIVE");
        enroll(premium, active, "ACTIVE");
        Long basicWork = assignment(basic, NOW.plusHours(5));
        assignment(premium, NOW.plusHours(5));

        assertThat(assignments.findAllForStudent(active, List.of(PlanName.BASIC), PageRequest.of(0, 10)))
                .extracting("id").containsExactly(basicWork);
        assertThat(assignments.findNotSubmittedDueBetween(active, List.of(PlanName.BASIC), NOW, NOW.plusDays(1),
                PageRequest.of(0, 10))).extracting("id").containsExactly(basicWork);
        assertThat(assignments.findAllForStudent(active, List.of(PlanName.values()), PageRequest.of(0, 10)))
                .hasSize(2);
    }

    @Test
    void submissionListSkipsStudentsWhoLeftTheCourse() {
        Long course = course("BASIC");
        enroll(course, active, "ACTIVE");
        enroll(course, gone, "INACTIVE");
        Long work = assignment(course, null);
        submit(work, active);
        submit(work, gone);

        assertThat(submissions.findOfActiveStudents(work, null, PageRequest.of(0, 10)))
                .extracting(submission -> submission.getStudent().getId()).containsExactly(active);
        assertThat(submissions.findOfActiveStudents(work, AssignmentSubmissionStatus.GRADED, PageRequest.of(0, 10)))
                .isEmpty();
        assertThat(submissions.findSubmitters(List.of(work))).hasSize(2);
    }

    @Test
    void reminderLookupsRun() {
        Long course = course("BASIC");
        enroll(course, active, "ACTIVE");
        Long premium = course("PREMIUM");
        enroll(premium, gone, "ACTIVE");
        Long due = assignment(course, NOW.plusHours(3));
        jdbc.update("INSERT INTO student_stats (student_id, total_xp, current_streak, longest_streak, streak_freeze_count, "
                + "total_study_minutes, last_activity_date, updated_at) VALUES (?, 0, 5, 5, 0, 0, ?, now())",
                active, LocalDate.of(2026, 10, 23));

        assertThat(assignments.findDueReminders(NOW, NOW.plusHours(24)))
                .extracting(AssignmentRepository.DueReminder::assignmentId, AssignmentRepository.DueReminder::studentId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(due, active));
        assertThat(stats.findStreaksAtRisk((short) 3, LocalDate.of(2026, 10, 23), LocalDate.of(2026, 10, 24)))
                .extracting(stat -> stat.getStudent().getId()).contains(active);  // other tests' students may match too
        assertThat(stats.findByStudentIdIn(List.of(active, gone))).hasSize(1);
        assertThat(subscriptions.findActivePlans(List.of(active), SubscriptionStatus.ACTIVE, NOW)).isEmpty();
        // Seeded demo enrollments may also lack a plan, so only this test's students are checked.
        assertThat(courseStudents.findActiveWithoutPlan(PlanName.PREMIUM, List.of(PlanName.PREMIUM), NOW))
                .extracting(enrollment -> enrollment.getStudent().getId()).contains(gone).doesNotContain(active);
        assertThat(courseStudents.deactivateWithoutPlan(PlanName.PREMIUM, List.of(PlanName.PREMIUM), NOW, NOW))
                .isPositive();
        assertThat(enrollmentStatus(premium, gone)).isEqualTo("INACTIVE");
        assertThat(enrollmentStatus(course, active)).isEqualTo("ACTIVE");
    }

    private String enrollmentStatus(Long course, Long student) {
        return jdbc.queryForObject("SELECT status FROM class_students WHERE class_id = ? AND student_id = ?",
                String.class, course, student);
    }

    private Long user(String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT notification', ?, 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-notification-" + UUID.randomUUID() + "@example.test", role);
    }

    private Long course(String requiredPlan) {
        return jdbc.queryForObject("INSERT INTO classes (name, teacher_id, is_active, required_plan, created_at) "
                + "VALUES ('IT class', ?, true, ?, now()) RETURNING id", Long.class, teacher, requiredPlan);
    }

    private void enroll(Long course, Long student, String status) {
        jdbc.update("INSERT INTO class_students (class_id, student_id, status, joined_at) VALUES (?, ?, ?, now())",
                course, student, status);
    }

    private Long assignment(Long course, LocalDateTime deadline) {
        return jdbc.queryForObject("INSERT INTO assignments (title, class_id, teacher_id, module_type, ref_id, deadline_at, "
                + "content_updated_at, created_at) VALUES ('IT work', ?, ?, 'GRAMMAR', 1, ?, now(), now()) RETURNING id",
                Long.class, course, teacher, deadline);
    }

    private void submit(Long assignment, Long student) {
        jdbc.update("INSERT INTO assignment_submissions (assignment_id, student_id, status, submitted_at) "
                + "VALUES (?, ?, 'SUBMITTED', now())", assignment, student);
    }
}
