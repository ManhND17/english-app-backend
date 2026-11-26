package com.example.english_app.integration;

import com.example.english_app.service.practice.TutorExerciseAdapter;
import com.example.english_app.service.tutor.port.ExercisePort.ResultItem;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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

import static org.assertj.core.api.Assertions.assertThat;

/** What the tutor may read of a student's skill exercise attempts: only their own, only once submitted. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TutorExerciseAdapter.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class TutorExerciseAdapterPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 20, 9, 0);

    @Autowired private TutorExerciseAdapter adapter;
    @Autowired private JdbcTemplate jdbc;

    private Long student;
    private Long other;
    private Long exercise;
    private Long item;

    @BeforeEach
    void seed() {
        student = user();
        other = user();
        Short grammar = jdbc.queryForObject("SELECT id FROM grammar_points WHERE code = 'PRESENT_PERFECT'",
                Short.class);
        exercise = jdbc.queryForObject("""
                INSERT INTO skill_exercises (skill, cefr_level, grammar_point_id, title, passage, status, origin,
                    published_at, created_at, updated_at)
                VALUES ('GRAMMAR', 'B1', ?, 'IT since and for', 'Text', 'PUBLISHED', 'MANUAL', ?, now(), now())
                RETURNING id
                """, Long.class, grammar, NOW);
        item = jdbc.queryForObject("""
                INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                    explanation_vi)
                VALUES (?, 1, 'MULTIPLE_CHOICE', '["I ___ here since 2020."]'::jsonb,
                    '["am living", "have lived"]'::jsonb, 'have lived', 'Since + mốc thời gian.')
                RETURNING id
                """, Long.class, exercise);
    }

    @Test
    void theStudentsOwnSubmittedItemIsReadWithAnswerAndExplanation() {
        Long attempt = attempt(student, "SUBMITTED", "am living", false);

        assertThat(adapter.submittedItem(student, attempt, item)).contains(new ResultItem(exercise, "IT since and for",
                "Present perfect", "I ___ here since 2020. (am living · have lived)", "am living", "have lived", false,
                "Since + mốc thời gian."));
    }

    @Test
    void anotherStudentsAttemptAnUnsubmittedOneOrAWrongItemIsNotRead() {
        Long othersAttempt = attempt(other, "SUBMITTED", "have lived", true);
        Long open = attempt(student, "IN_PROGRESS", "am living", false);

        assertThat(adapter.submittedItem(student, othersAttempt, item)).isEmpty();
        assertThat(adapter.submittedItem(student, open, item)).isEmpty();
        assertThat(adapter.submittedItem(student, othersAttempt, item + 1_000_000)).isEmpty();
    }

    @Test
    void onlySubmittedExercisesCountAsSolved() {
        attempt(student, "IN_PROGRESS", null, false);

        assertThat(adapter.submittedExercises(student, List.of(exercise))).isEmpty();

        attempt(other, "SUBMITTED", "have lived", true);
        assertThat(adapter.submittedExercises(student, List.of(exercise))).isEmpty();
        assertThat(adapter.submittedExercises(other, List.of(exercise, 9_999_999L))).isEqualTo(Set.of(exercise));
        assertThat(adapter.submittedExercises(other, List.of())).isEmpty();
    }

    private Long user() {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at,
                    updated_at)
                VALUES (?, 'x', 'Tutor tester', 'STUDENT', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-tutor-" + UUID.randomUUID() + "@example.test");
    }

    private Long attempt(Long studentId, String status, String answer, boolean correct) {
        boolean submitted = status.equals("SUBMITTED");
        Long attempt = jdbc.queryForObject("""
                INSERT INTO skill_exercise_attempts (exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, correct_count, total_count, score)
                VALUES (?, ?, (SELECT count(*) + 1 FROM skill_exercise_attempts WHERE exercise_id = ? AND student_id = ?),
                    ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Long.class, exercise, studentId, exercise, studentId, status, NOW.minusHours(1),
                submitted ? NOW : null, submitted ? (correct ? 1 : 0) : null, submitted ? 1 : null,
                submitted ? (correct ? 100 : 0) : null);
        if (answer != null) {
            jdbc.update("INSERT INTO skill_exercise_attempt_answers (attempt_id, item_id, answer, is_correct) "
                    + "VALUES (?, ?, ?, ?)", attempt, item, answer, correct);
        }
        return attempt;
    }
}
