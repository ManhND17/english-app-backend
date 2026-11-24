package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.repository.admin.AdminLearningStore;
import com.example.english_app.repository.admin.AdminLearningStore.ExerciseScore;
import com.example.english_app.repository.admin.AdminLearningStore.ExerciseTotals;
import com.example.english_app.repository.admin.AdminLearningStore.LevelPair;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapNow;
import com.example.english_app.repository.admin.AdminLearningStore.RoadmapPeriod;
import com.example.english_app.repository.admin.AdminLearningStore.SkillActivity;
import com.example.english_app.repository.admin.AdminLearningStore.SkillMastery;
import com.example.english_app.repository.admin.AdminLearningStore.SpeakingTotals;
import com.example.english_app.repository.admin.AdminLearningStore.TypeActivity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The learning-outcome SQL against real PostgreSQL. Range queries use 2031 so rows seeded by migrations do not
 * interfere; snapshots are compared before and after inserting.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AdminLearningStore.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AdminLearningStorePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final LocalDateTime FROM = LocalDateTime.of(2031, 3, 1, 0, 0);
    private static final LocalDateTime UNTIL = LocalDateTime.of(2031, 4, 1, 0, 0);
    private static final LocalDateTime IN_RANGE = LocalDateTime.of(2031, 3, 10, 9, 0);

    @Autowired private AdminLearningStore store;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void activityIsGroupedBySkillAndByTypeWithinTheRange() {
        Long a = student();
        Long b = student();
        event(a, "VOCAB_REVIEWED", "VOCABULARY", 100, IN_RANGE);
        event(a, "VOCAB_REVIEWED", "VOCABULARY", 50, IN_RANGE);
        event(b, "VOCAB_ROUND_COMPLETED", "VOCABULARY", null, IN_RANGE);
        event(b, "ROADMAP_COMPLETED", null, null, IN_RANGE);
        event(b, "VOCAB_REVIEWED", "VOCABULARY", 0, LocalDateTime.of(2031, 4, 1, 0, 0));

        List<SkillActivity> skills = store.skillActivity(FROM, UNTIL);
        List<TypeActivity> types = store.typeActivity(FROM, UNTIL);

        assertThat(skills).singleElement().satisfies(skill -> {
            assertThat(skill.skill()).isEqualTo(LearnerSkill.VOCABULARY);
            assertThat(skill.events()).isEqualTo(3);
            assertThat(skill.learners()).isEqualTo(2);
            assertThat(skill.averageScore()).isEqualTo(75);
        });
        assertThat(types).extracting(TypeActivity::type, TypeActivity::events).containsExactly(
                tuple(LearningEventType.VOCAB_REVIEWED, 2L),
                tuple(LearningEventType.ROADMAP_COMPLETED, 1L),
                tuple(LearningEventType.VOCAB_ROUND_COMPLETED, 1L));
        assertThat(store.roadmapPeriod(FROM, UNTIL).roadmapsCompleted()).isEqualTo(1);
    }

    @Test
    void masteryAveragesAndTrendsAreCountedPerSkill() {
        List<SkillMastery> before = store.skillMastery();
        skillState(student(), "LISTENING", "60", "UP");
        skillState(student(), "LISTENING", "81", "DOWN");
        skillState(student(), "LISTENING", null, "UP");

        SkillMastery listening = store.skillMastery().stream()
                .filter(row -> row.skill() == LearnerSkill.LISTENING).findFirst().orElseThrow();

        long learnersBefore = before.stream().filter(row -> row.skill() == LearnerSkill.LISTENING)
                .mapToLong(SkillMastery::learners).sum();
        assertThat(listening.learners()).isEqualTo(learnersBefore + 2);
        if (learnersBefore == 0) {
            assertThat(listening.averageMastery()).isEqualTo(71);
            assertThat(listening.improving()).isEqualTo(1);
            assertThat(listening.declining()).isEqualTo(1);
        }
    }

    @Test
    void levelPairsJoinThePlacementWithTheCurrentLevel() {
        List<LevelPair> before = store.levelPairs();
        Long placedAndProfiled = student();
        placement(placedAndProfiled, "A2");
        profile(placedAndProfiled, "B1");
        placement(student(), "A2");

        List<LevelPair> after = store.levelPairs();

        assertThat(count(after, CefrLevel.A2, CefrLevel.B1) - count(before, CefrLevel.A2, CefrLevel.B1)).isEqualTo(1);
        assertThat(count(after, CefrLevel.A2, null) - count(before, CefrLevel.A2, null)).isEqualTo(1);
    }

    @Test
    void roadmapCompletionUsesEachLearnersLatestVersion() {
        RoadmapNow before = store.roadmapNow();
        Long learner = student();
        module(learner, 1, "m1", "COMPLETED", null);
        module(learner, 2, "m1", "COMPLETED", IN_RANGE);
        module(learner, 2, "m2", "NOT_STARTED", null);
        Long finished = student();
        module(finished, 1, "m1", "COMPLETED", IN_RANGE);

        RoadmapNow after = store.roadmapNow();
        RoadmapPeriod period = store.roadmapPeriod(FROM, UNTIL);

        assertThat(after.learners()).isEqualTo(before.learners() + 2);
        assertThat(after.finished()).isEqualTo(before.finished() + 1);
        assertThat(period.modulesCompleted()).isEqualTo(2);
        assertThat(period.learners()).isEqualTo(2);
        if (before.learners() == 0) {
            assertThat(after.averageCompletion()).isEqualTo(75);
        }
    }

    @Test
    void speakingScoresAverageOnlyCompletedSessions() {
        Long learner = student();
        session(learner, "COMPLETED", 80, IN_RANGE);
        session(learner, "COMPLETED", 61, IN_RANGE);
        session(learner, "EVALUATION_FAILED", 10, IN_RANGE);
        session(learner, "ONGOING", null, IN_RANGE);
        session(learner, "EVALUATING", null, IN_RANGE);
        session(learner, "CANCELLED", null, IN_RANGE);

        SpeakingTotals totals = store.speaking(FROM, UNTIL);

        assertThat(totals.started()).isEqualTo(6);
        assertThat(totals.completed()).isEqualTo(2);
        assertThat(totals.evaluationFailed()).isEqualTo(1);
        assertThat(totals.cancelled()).isEqualTo(1);
        assertThat(totals.inProgress()).isEqualTo(2);
        assertThat(totals.averageFluency()).isEqualTo(71);
    }

    @Test
    void lowScoringExercisesNeedEnoughAttemptsAndAreLowestFirst() {
        ExerciseTotals before = store.exercises(FROM, UNTIL);
        Long hard = exercise("IT hard", "PUBLISHED");
        Long easy = exercise("IT easy", "PUBLISHED");
        Long rare = exercise("IT rare", "PUBLISHED");
        exercise("IT unused", "PUBLISHED");
        Long draft = exercise("IT draft", "DRAFT");
        for (int i = 0; i < 5; i++) {
            attempt(hard, 20 + i);
            attempt(easy, 90);
            attempt(draft, 10);
        }
        attempt(rare, 5);

        List<ExerciseScore> low = store.lowScoringExercises(FROM, UNTIL, 5, 50, 5);
        List<ExerciseScore> popular = store.mostAttemptedExercises(FROM, UNTIL, 2);
        ExerciseTotals after = store.exercises(FROM, UNTIL);

        assertThat(low).extracting(ExerciseScore::exerciseId, ExerciseScore::attempts, ExerciseScore::averageScore)
                .containsExactly(tuple(hard, 5L, 22));
        assertThat(popular).extracting(ExerciseScore::exerciseId).containsExactlyInAnyOrder(hard, easy);
        assertThat(after.published()).isEqualTo(before.published() + 4);
        assertThat(after.neverAttempted()).isEqualTo(before.neverAttempted() + 1);
        assertThat(after.attempts()).isEqualTo(16);
    }

    private static long count(List<LevelPair> pairs, CefrLevel placement, CefrLevel current) {
        return pairs.stream().filter(p -> p.placement() == placement && p.current() == current)
                .mapToLong(LevelPair::learners).sum();
    }

    private Long student() {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT learning', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-learning-" + UUID.randomUUID() + "@example.test");
    }

    private void event(Long student, String type, String skill, Integer score, LocalDateTime occurredAt) {
        jdbc.update("""
                INSERT INTO learning_events (event_id, student_id, event_type, source, source_reference, skill, score,
                    occurred_at)
                VALUES (?, ?, ?, 'VOCAB_REVIEW', ?, ?, ?, ?)
                """, UUID.randomUUID(), student, type, UUID.randomUUID().toString(), skill, score, occurredAt);
    }

    private void skillState(Long student, String skill, String mastery, String trend) {
        jdbc.update("""
                INSERT INTO learner_skill_states (student_id, skill, source, mastery, trend)
                VALUES (?, ?, 'PRACTICE', CAST(? AS numeric), ?)
                """, student, skill, mastery, trend);
    }

    private void placement(Long student, String level) {
        jdbc.update("""
                INSERT INTO student_onboarding (student_id, placement_cefr_level, placement_completed_at,
                    onboarding_completed)
                VALUES (?, ?, now(), false)
                """, student, level);
    }

    private void profile(Long student, String level) {
        jdbc.update("INSERT INTO learner_profiles (student_id, cefr_level) VALUES (?, ?)", student, level);
    }

    private void module(Long student, int version, String key, String status, LocalDateTime completedAt) {
        boolean done = "COMPLETED".equals(status);
        jdbc.update("""
                INSERT INTO roadmap_module_progress (student_id, roadmap_version, week_number, module_index,
                    module_key, module_type, done_count, total_count, status, completed_at)
                VALUES (?, ?, 1, 0, ?, 'VOCABULARY', ?, 1, ?, ?)
                """, student, version, key, done ? 1 : 0, status,
                completedAt != null ? completedAt : done ? LocalDateTime.of(2030, 1, 1, 0, 0) : null);
    }

    private void session(Long student, String status, Integer fluency, LocalDateTime startedAt) {
        jdbc.update("""
                INSERT INTO speaking_sessions (student_id, scenario_id, status, hint_used_count, fluency_score,
                    started_at)
                VALUES (?, (SELECT MIN(id) FROM speaking_scenarios), ?, 0, ?, ?)
                """, student, status, fluency, startedAt);
    }

    private Long exercise(String title, String status) {
        return jdbc.queryForObject("""
                INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, passage, status, origin,
                    published_at, created_at, updated_at)
                VALUES ('READING', 'A2', (SELECT MIN(id) FROM topics), ?, 'IT passage', ?, 'MANUAL', ?, now(), now())
                RETURNING id
                """, Long.class, title, status, "PUBLISHED".equals(status) ? IN_RANGE : null);
    }

    private void attempt(Long exercise, int score) {
        jdbc.update("""
                INSERT INTO skill_exercise_attempts (exercise_id, student_id, attempt_no, status, started_at,
                    submitted_at, correct_count, total_count, score)
                VALUES (?, ?, 1, 'SUBMITTED', ?, ?, 1, 4, ?)
                """, exercise, student(), IN_RANGE, IN_RANGE, score);
    }
}
