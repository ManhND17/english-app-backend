package com.example.english_app.integration;

import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.practice.ExerciseContentValidator;
import com.example.english_app.service.practice.ExerciseGrader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** V92 starter exercises: the expected set, each one valid for its phase and answerable with its own key. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class SkillPracticeSampleExercisesPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final List<String> SAMPLE_TITLES = List.of(
            "Lan's busy morning", "A birthday dinner by the river", "Working from home: one year later",
            "Present simple: daily habits", "Past simple: last weekend", "Present perfect: experiences",
            "Finding the bus to the old town");

    @Autowired private SkillExerciseRepository exercises;
    @Autowired private SkillExerciseItemRepository items;
    @Autowired private JdbcTemplate jdbc;

    private final ExerciseContentValidator validator = new ExerciseContentValidator();

    @Test
    void readingAndGrammarArePublishedPerLevelAndListeningWaitsForItsAudio() {
        List<String> rows = jdbc.queryForList("""
                SELECT skill || ' ' || cefr_level || ' ' || status FROM skill_exercises
                WHERE origin = 'MANUAL' AND title IN (?, ?, ?, ?, ?, ?, ?) ORDER BY skill, cefr_level
                """, String.class, SAMPLE_TITLES.toArray());

        assertThat(rows).containsExactly(
                "GRAMMAR A1 PUBLISHED", "GRAMMAR A2 PUBLISHED", "GRAMMAR B1 PUBLISHED",
                "LISTENING A2 DRAFT",
                "READING A1 PUBLISHED", "READING A2 PUBLISHED", "READING B1 PUBLISHED");
    }

    @Test
    void everySampleIsValidAndItsOwnKeyGradesFullMarks() {
        List<SkillExercise> samples = exercises.findAll().stream()
                .filter(exercise -> SAMPLE_TITLES.contains(exercise.getTitle()))
                .toList();
        assertThat(samples).hasSize(SAMPLE_TITLES.size());

        for (SkillExercise exercise : samples) {
            var questions = items.findAllByExerciseIdOrderByPositionAsc(exercise.getId());
            var phase = exercise.getStatus() == ExerciseStatus.PUBLISHED
                    ? ExerciseContentValidator.Phase.PUBLISH
                    : ExerciseContentValidator.Phase.DRAFT;
            var validation = validator.validate(exercise, questions, phase);
            assertThat(validation.errors()).as(exercise.getTitle()).isEmpty();
            assertThat(validation.warnings()).as(exercise.getTitle()).isEmpty();
            assertThat(questions).as(exercise.getTitle())
                    .allMatch(question -> ExerciseGrader.isCorrect(question, question.getExpectedAnswer()));
        }
    }
}
