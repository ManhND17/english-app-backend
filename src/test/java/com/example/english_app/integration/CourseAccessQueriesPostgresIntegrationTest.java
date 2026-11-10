package com.example.english_app.integration;

import com.example.english_app.entity.classroom.CourseWeekActivity;
import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseLiveAttendanceRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The JPQL behind course-library access, the learner's assignment lists, the nightly plan expiry and the live-session
 * lock, against real PostgreSQL (the typed refId rule, DRAFT weeks, ENDED courses of former students).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class CourseAccessQueriesPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final List<PlanName> NO_PLAN = List.of(PlanName.BASIC);

    @Autowired private CourseWeekActivityRepository activities;
    @Autowired private AssignmentRepository assignments;
    @Autowired private CourseStudentRepository courseStudents;
    @Autowired private CourseLiveAttendanceRepository attendances;
    @Autowired private JdbcTemplate jdbc;

    private Long teacher;
    private Long student;

    @BeforeEach
    void setUp() {
        teacher = user("TEACHER");
        student = user("STUDENT");
    }

    @Test
    void activityAccessIsTypedPublishedActiveAndEnrolledOnly() {
        Long course = course("PREMIUM", "IN_PROGRESS", true);
        enroll(course, student, "ACTIVE");
        Long published = week(course, 1, "PUBLISHED");
        Long draft = week(course, 2, "DRAFT");
        activity(published, "VOCABULARY", 900L, null);
        activity(draft, "VOCABULARY", 901L, null);

        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.VOCABULARY, 900L)).isTrue();
        // The same number of another kind must not open anything.
        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.SPEAKING, 900L)).isFalse();
        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.PRONUNCIATION, 900L)).isFalse();
        // A DRAFT week is not published to the learner.
        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.VOCABULARY, 901L)).isFalse();

        Long outsider = user("STUDENT");
        assertThat(activities.existsInPublishedWeeksForStudent(outsider, CourseActivityType.VOCABULARY, 900L)).isFalse();
        Long left = user("STUDENT");
        enroll(course, left, "INACTIVE");
        assertThat(activities.existsInPublishedWeeksForStudent(left, CourseActivityType.VOCABULARY, 900L)).isFalse();

        jdbc.update("UPDATE classes SET is_active = false WHERE id = ?", course);
        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.VOCABULARY, 900L)).isFalse();
    }

    @Test
    void aGrammarPointIdStoredInRefIdIsNotAnExerciseReference() {
        Long course = course("PREMIUM", "IN_PROGRESS", true);
        enroll(course, student, "ACTIVE");
        Long week = week(course, 1, "PUBLISHED");
        Short grammarPoint = jdbc.queryForObject("INSERT INTO grammar_points (code, name_vi, name_en, cefr_level) "
                + "VALUES (?, 'x', 'x', 'B1') RETURNING id", Short.class, "IT-" + UUID.randomUUID().toString().substring(0, 8));
        // Auto-suggested shape: refId and grammarPointId hold the same grammar-point id.
        activity(week, "GRAMMAR", grammarPoint.longValue(), grammarPoint.longValue());
        // A teacher-picked exercise: refId is an exercise id, the grammar point is a separate field.
        activity(week, "GRAMMAR", grammarPoint + 1000L, grammarPoint.longValue());

        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.GRAMMAR, grammarPoint.longValue())).isFalse();
        assertThat(activities.existsInPublishedWeeksForStudent(student, CourseActivityType.GRAMMAR, grammarPoint + 1000L)).isTrue();
    }

    @Test
    void endedCoursesStayReadableForAFormerStudentWithoutAPlanButAreNotToDo() {
        Long ended = course("PREMIUM", "ENDED", true);
        Long running = course("PREMIUM", "IN_PROGRESS", true);
        enroll(ended, student, "ACTIVE");
        enroll(running, student, "ACTIVE");
        Long endedWork = assignment(ended);
        Long runningWork = assignment(running);

        List<Long> all = ids(assignments.findAllForStudent(student, NO_PLAN, PageRequest.of(0, 20)).getContent());
        assertThat(all).containsExactly(endedWork).doesNotContain(runningWork);

        assertThat(assignments.findNotSubmittedForStudent(student, NO_PLAN, PageRequest.of(0, 20)).getContent()).isEmpty();

        jdbc.update("INSERT INTO assignment_submissions (assignment_id, student_id, status, submitted_at) "
                + "VALUES (?, ?, 'GRADED', now())", endedWork, student);
        assertThat(ids(assignments.findForStudentBySubmissionStatus(student, NO_PLAN,
                Set.of(AssignmentSubmissionStatus.GRADED), PageRequest.of(0, 20)).getContent())).containsExactly(endedWork);

        // With the plan the running course is listed and to do again.
        List<PlanName> premium = List.of(PlanName.BASIC, PlanName.PREMIUM);
        assertThat(ids(assignments.findNotSubmittedForStudent(student, premium, PageRequest.of(0, 20)).getContent()))
                .containsExactly(runningWork);
    }

    @Test
    void planExpiryRemovesStudentsOfRunningCoursesButNeverTheAlumniOfEndedOnes() {
        Long ended = course("PREMIUM", "ENDED", true);
        Long running = course("PREMIUM", "IN_PROGRESS", true);
        enroll(ended, student, "ACTIVE");
        enroll(running, student, "ACTIVE");
        LocalDateTime now = LocalDateTime.now();

        // Seeded courses and students share the table, so only this student's rows are asserted.
        assertThat(courseStudents.findActiveWithoutPlan(PlanName.PREMIUM, List.of(PlanName.PREMIUM, PlanName.PRO_MAX), now)
                .stream().filter(cs -> cs.getStudent().getId().equals(student))
                .map(cs -> cs.getCourse().getId())).containsExactly(running);
        courseStudents.deactivateWithoutPlan(PlanName.PREMIUM, List.of(PlanName.PREMIUM, PlanName.PRO_MAX), now, now);

        // Read through JDBC: the bulk update bypasses the persistence context.
        String sql = "SELECT status FROM class_students WHERE class_id = ? AND student_id = ?";
        assertThat(jdbc.queryForObject(sql, String.class, ended, student)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject(sql, String.class, running, student)).isEqualTo("INACTIVE");
    }

    @Test
    void liveSessionLockAndAttendanceLookupWork() {
        Long course = course("PRO_MAX", "IN_PROGRESS", true);
        Long week = week(course, 1, "PUBLISHED");
        Long live = activity(week, "LIVE_SESSION", null, null);
        Long other = activity(week, "LIVE_SESSION", null, null);
        jdbc.update("INSERT INTO course_live_attendances (activity_id, student_id, status, joined_at, study_minutes) "
                + "VALUES (?, ?, 'ON_TIME', now(), 60)", live, student);

        CourseWeekActivity locked = activities.findByIdForUpdate(live).orElseThrow();
        assertThat(locked.getId()).isEqualTo(live);
        assertThat(attendances.findByStudentIdAndActivityIdIn(student, Set.of(live, other)))
                .extracting(a -> a.getActivity().getId()).containsExactly(live);
    }

    private static List<Long> ids(List<com.example.english_app.entity.classroom.Assignment> list) {
        return list.stream().map(com.example.english_app.entity.classroom.Assignment::getId).toList();
    }

    private Long user(String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT course access', ?, 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-course-access-" + UUID.randomUUID() + "@example.test", role);
    }

    private Long course(String requiredPlan, String status, boolean active) {
        return jdbc.queryForObject("INSERT INTO classes (name, teacher_id, is_active, required_plan, status, created_at) "
                + "VALUES ('IT class', ?, ?, ?, ?, now()) RETURNING id", Long.class, teacher, active, requiredPlan, status);
    }

    private void enroll(Long course, Long student, String status) {
        jdbc.update("INSERT INTO class_students (class_id, student_id, status, joined_at) VALUES (?, ?, ?, now())",
                course, student, status);
    }

    private Long week(Long course, int number, String status) {
        return jdbc.queryForObject("INSERT INTO course_weeks (class_id, week_number, start_date, title, status) "
                + "VALUES (?, ?, current_date, 'IT week', ?) RETURNING id", Long.class, course, number, status);
    }

    private Long activity(Long week, String type, Long refId, Long grammarPointId) {
        return jdbc.queryForObject("INSERT INTO course_week_activities (week_id, day_of_week, activity_type, title, ref_id, "
                + "grammar_point_id) VALUES (?, 2, ?, 'IT activity', ?, ?) RETURNING id", Long.class,
                week, type, refId, grammarPointId);
    }

    private Long assignment(Long course) {
        return jdbc.queryForObject("INSERT INTO assignments (title, class_id, teacher_id, module_type, ref_id, deadline_at, "
                + "content_updated_at, created_at) VALUES ('IT work', ?, ?, 'GRAMMAR', 1, now() + interval '3 days', now(), now()) "
                + "RETURNING id", Long.class, course, teacher);
    }
}
