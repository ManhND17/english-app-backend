package com.example.english_app.integration;

import com.example.english_app.entity.course.CourseWeekActivity;
import com.example.english_app.repository.course.CourseWeekActivityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Live-session clash checks, the schedule lock, the teacher's week and the reminder query against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LiveScheduleQueriesPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime SEVEN_PM = LocalDateTime.of(2031, 3, 5, 19, 0);

    @Autowired private CourseWeekActivityRepository activities;
    @Autowired private JdbcTemplate jdbc;

    private Long teacher;

    @BeforeEach
    void setUp() {
        teacher = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT live schedule', 'TEACHER', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-live-schedule-" + UUID.randomUUID() + "@example.test");
    }

    @Test
    void scheduleLockRunsInsideTheTransaction() {
        assertThat(activities.lockLiveSchedule("live-schedule-teacher", teacher)).isEqualTo(1);
    }

    @Test
    void aCancelledSessionNoLongerBlocksItsSlot() {
        Long course = course("IN_PROGRESS");
        Long week = week(course, "PUBLISHED");
        Long cancelled = live(week, SEVEN_PM, "CANCELLED");
        LocalDateTime end = SEVEN_PM.plusMinutes(60);

        assertThat(activities.findConflictingLiveSessionsInCourse(course, SEVEN_PM, end, null)).isEmpty();
        Long other = course("IN_PROGRESS");
        assertThat(activities.findConflictingLiveSessionsForTeacher(teacher, other, SEVEN_PM, end, null)).isEmpty();

        jdbc.update("UPDATE course_week_activities SET live_status = 'SCHEDULED' WHERE id = ?", cancelled);
        assertThat(ids(activities.findConflictingLiveSessionsInCourse(course, SEVEN_PM, end, null)))
                .containsExactly(cancelled);
        assertThat(ids(activities.findConflictingLiveSessionsForTeacher(teacher, other, SEVEN_PM, end, null)))
                .containsExactly(cancelled);
    }

    @Test
    void theTeachersWeekShowsPublishedWeeksOnlyWithCancelledSessions() {
        Long course = course("IN_PROGRESS");
        Long published = week(course, "PUBLISHED");
        Long draft = week(course, "DRAFT");
        Long cancelled = live(published, SEVEN_PM, "CANCELLED");
        Long planned = live(published, SEVEN_PM.plusDays(1), "SCHEDULED");
        live(draft, SEVEN_PM.plusDays(2), "SCHEDULED");
        live(published, SEVEN_PM.plusDays(8), "SCHEDULED");

        LocalDateTime monday = SEVEN_PM.toLocalDate().atStartOfDay();
        assertThat(ids(activities.findLiveSessionsStartingBetween(List.of(course), monday, monday.plusDays(7))))
                .containsExactly(cancelled, planned);
    }

    @Test
    void onlyJoinableSessionsStartingInTheWindowAreReminded() {
        Long course = course("IN_PROGRESS");
        Long published = week(course, "PUBLISHED");
        Long due = live(published, SEVEN_PM, "SCHEDULED");
        live(published, SEVEN_PM.plusMinutes(5), "CANCELLED");
        live(published, SEVEN_PM.plusMinutes(45), "SCHEDULED");
        live(week(course, "DRAFT"), SEVEN_PM, "SCHEDULED");
        live(week(course("ENDED"), "PUBLISHED"), SEVEN_PM, "SCHEDULED");

        List<CourseWeekActivity> reminded = activities.findLiveSessionsToRemind(SEVEN_PM.minusMinutes(30), SEVEN_PM);

        assertThat(ids(reminded)).containsExactly(due);
        assertThat(reminded.get(0).getWeek().getCourse().getTeacher().getId()).isEqualTo(teacher);
    }

    private static List<Long> ids(List<CourseWeekActivity> list) {
        return list.stream().map(CourseWeekActivity::getId).toList();
    }

    private Long course(String status) {
        return jdbc.queryForObject("INSERT INTO courses (name, teacher_id, is_active, required_plan, status, created_at) "
                + "VALUES ('IT live', ?, true, 'PRO_MAX', ?, now()) RETURNING id", Long.class, teacher, status);
    }

    private Long week(Long course, String status) {
        Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(week_number), 0) + 1 FROM course_weeks WHERE course_id = ?",
                Integer.class, course);
        return jdbc.queryForObject("INSERT INTO course_weeks (course_id, week_number, start_date, title, status) "
                + "VALUES (?, ?, DATE '2031-03-03', 'IT week', ?) RETURNING id", Long.class, course, next, status);
    }

    private Long live(Long week, LocalDateTime startsAt, String status) {
        return jdbc.queryForObject("INSERT INTO course_week_activities (week_id, day_of_week, activity_type, title, "
                + "live_status, exact_starts_at, exact_ends_at) VALUES (?, 3, 'LIVE_SESSION', 'IT live', ?, ?, ?) "
                + "RETURNING id", Long.class, week, status, startsAt, startsAt.plusMinutes(60));
    }
}
