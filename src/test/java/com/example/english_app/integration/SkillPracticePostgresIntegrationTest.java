package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V89–V91 constraints and the skill practice queries against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class SkillPracticePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 21, 9, 0);

    @Autowired private SkillExerciseRepository exercises;
    @Autowired private SkillExerciseAttemptRepository attempts;
    @Autowired private AssignmentRepository assignments;
    @Autowired private JdbcTemplate jdbc;

    private Long student;
    private Short topic;
    private Short otherTopic;
    private Short grammarPoint;

    @BeforeEach
    void seed() {
        student = user("STUDENT");
        List<Short> topics = jdbc.queryForList("SELECT id FROM topics ORDER BY id LIMIT 2", Short.class);
        topic = topics.get(0);
        otherTopic = topics.get(1);
        grammarPoint = jdbc.queryForObject("SELECT id FROM grammar_points WHERE code = 'PRESENT_PERFECT'", Short.class);
        // Other tests' exercises must not be suggested here.
        jdbc.update("UPDATE skill_exercises SET status = 'ARCHIVED' WHERE status = 'PUBLISHED'");
    }

    @Test
    void suggestionSkipsRecentWorkPrefersTheRoadmapTopicThenTheNewest() {
        Long done = exercise("READING", "A2", topic, null, "PUBLISHED", NOW.minusDays(3));
        Long older = exercise("READING", "A2", otherTopic, null, "PUBLISHED", NOW.minusDays(2));
        Long onRoadmap = exercise("READING", "A2", topic, null, "PUBLISHED", NOW.minusDays(5));
        exercise("READING", "B1", topic, null, "PUBLISHED", NOW.minusDays(1));
        exercise("READING", "A2", topic, null, "DRAFT", null);
        attempt(done, "SUBMITTED", NOW.minusDays(1), 80);

        List<SkillExercise> roadmapFirst = exercises.findSuggestions(student, PracticeSkill.READING, CefrLevel.A2,
                NOW.minusDays(7), Set.of(topic), PageRequest.of(0, 5));
        List<SkillExercise> newestFirst = exercises.findSuggestions(student, PracticeSkill.READING, CefrLevel.A2,
                NOW.minusDays(7), Set.of((short) -1), PageRequest.of(0, 5));

        assertThat(roadmapFirst).extracting(SkillExercise::getId).containsExactly(onRoadmap, older);
        assertThat(newestFirst).extracting(SkillExercise::getId).containsExactly(older, onRoadmap);
    }

    @Test
    void grammarPointNeverPractisedComesFirst() {
        Short practised = jdbc.queryForObject("SELECT id FROM grammar_points WHERE code <> 'PRESENT_PERFECT' "
                + "AND cefr_level = 'B1' ORDER BY id LIMIT 1", Short.class);
        Long practisedNew = exercise("GRAMMAR", "B1", null, practised, "PUBLISHED", NOW.minusDays(1));
        Long practisedOld = exercise("GRAMMAR", "B1", null, practised, "PUBLISHED", NOW.minusDays(30));
        Long fresh = exercise("GRAMMAR", "B1", null, grammarPoint, "PUBLISHED", NOW.minusDays(9));
        attempt(practisedOld, "SUBMITTED", NOW.minusDays(20), 70);

        assertThat(exercises.findSuggestions(student, PracticeSkill.GRAMMAR, CefrLevel.B1, NOW.minusDays(7),
                Set.of((short) -1), PageRequest.of(0, 5)))
                .extracting(SkillExercise::getId).containsExactly(fresh, practisedNew, practisedOld);
    }

    @Test
    void onlyOneOpenAttemptPerStudentAndExercise() {
        Long exercise = exercise("READING", "A2", topic, null, "PUBLISHED", NOW);
        attempt(exercise, "IN_PROGRESS", null, null);

        assertThatThrownBy(() -> attempt(exercise, "IN_PROGRESS", null, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void statsPerSkillAndPerExercise() {
        Long first = exercise("READING", "A2", topic, null, "PUBLISHED", NOW);
        Long second = exercise("READING", "A2", topic, null, "PUBLISHED", NOW);
        attempt(first, "SUBMITTED", NOW.minusHours(3), 60);
        attempt(first, "SUBMITTED", NOW.minusHours(2), 90);
        attempt(second, "SUBMITTED", NOW.minusHours(1), 75);
        attempt(second, "IN_PROGRESS", null, null);

        assertThat(attempts.statsBySkill(student)).singleElement().satisfies(stat -> {
            assertThat(stat.skill()).isEqualTo(PracticeSkill.READING);
            assertThat(stat.attemptCount()).isEqualTo(3);
            assertThat(stat.exerciseCount()).isEqualTo(2);
            assertThat(stat.averageScore()).isEqualTo(75.0);
            assertThat(stat.lastSubmittedAt()).isEqualTo(NOW.minusHours(1));
        });
        assertThat(attempts.statsByExercise(student, List.of(first, second)))
                .filteredOn(stat -> stat.exerciseId().equals(first)).singleElement()
                .satisfies(stat -> {
                    assertThat(stat.bestScore()).isEqualTo((short) 90);
                    assertThat(stat.submittedCount()).isEqualTo(2);
                });
        assertThat(attempts.existsByStudentIdAndStatusAndSubmittedAtGreaterThanEqual(
                student, ExerciseAttemptStatus.SUBMITTED, NOW.minusHours(1))).isTrue();
    }

    @Test
    void readingAssignmentAndSkillExercisePlanItemAreAllowedAndFindTheAssignedVersion() {
        Long teacher = user("TEACHER");
        Long course = jdbc.queryForObject("INSERT INTO classes (name, teacher_id, is_active, created_at) "
                + "VALUES ('IT class', ?, true, now()) RETURNING id", Long.class, teacher);
        jdbc.update("INSERT INTO class_students (class_id, student_id, status, joined_at) VALUES (?, ?, 'ACTIVE', now())",
                course, student);
        Long archived = exercise("READING", "A2", topic, null, "ARCHIVED", NOW.minusDays(9));
        Long notAssigned = exercise("READING", "A2", topic, null, "ARCHIVED", NOW.minusDays(9));
        jdbc.update("""
                INSERT INTO assignments (class_id, teacher_id, title, module_type, ref_id, content_updated_at, created_at)
                VALUES (?, ?, 'Read', 'READING', ?, now(), now())
                """, course, teacher, archived);

        assertThat(assignments.isSkillExerciseAssigned(student, archived)).isTrue();
        assertThat(assignments.isSkillExerciseAssigned(student, notAssigned)).isFalse();

        Long plan = jdbc.queryForObject("""
                INSERT INTO today_plans (student_id, plan_date, timezone, rules_version, budget_minutes, input_hash,
                    generated_at, expires_at)
                VALUES (?, current_date, 'Asia/Ho_Chi_Minh', 'it', 15, 'it', now(), now() + interval '1 day')
                RETURNING id
                """, Long.class, student);
        jdbc.update("""
                INSERT INTO today_plan_items (plan_id, recommendation_id, type, skill, target_json, navigation_json,
                    reason_code, estimated_minutes, position, last_included_revision)
                VALUES (?, 'it-1', 'SKILL_EXERCISE', 'READING', '{}'::jsonb, '{}'::jsonb, 'WEAK_SKILL', 6, 0, 1)
                """, plan);
    }

    private Long user(String role) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'Skill tester', ?, 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-skill-" + UUID.randomUUID() + "@example.test", role);
    }

    private Long exercise(String skill, String cefr, Short topicId, Short grammarPointId, String status,
            LocalDateTime publishedAt) {
        boolean listening = skill.equals("LISTENING");
        return jdbc.queryForObject("""
                INSERT INTO skill_exercises (skill, cefr_level, topic_id, grammar_point_id, title, passage, transcript,
                    status, origin, published_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'IT exercise', ?, ?, ?, 'MANUAL', ?, now(), now()) RETURNING id
                """, Long.class, skill, cefr, topicId, grammarPointId, listening ? null : "Text",
                listening ? "A: Hi." : null, status, publishedAt == null && status.equals("PUBLISHED") ? NOW : publishedAt);
    }

    private void attempt(Long exerciseId, String status, LocalDateTime submittedAt, Integer score) {
        boolean submitted = status.equals("SUBMITTED");
        jdbc.update("""
                INSERT INTO skill_exercise_attempts (exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, correct_count, total_count, score)
                VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?)
                """, exerciseId, student, status, NOW.minusDays(30), submittedAt,
                submitted ? 3 : null, submitted ? 5 : null, score);
    }
}
