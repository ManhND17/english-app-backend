package com.example.english_app.integration;

import com.example.english_app.repository.subscription.PaymentTransactionRepository;
import com.example.english_app.repository.subscription.StoreSubscriptionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.service.user.AccountDataPurgeService;
import com.example.english_app.service.user.AccountIdentityAnonymizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class AccountHardDeletePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final Set<String> NOT_DELETED = Set.of(
            "courses.teacher_id", "assignments.teacher_id", "teaching_materials.teacher_id",
            "vocabulary.created_by", "skill_exercises.created_by", "skill_exercises.published_by");

    @Autowired private UserRepository userRepository;
    @Autowired private VocabularyRepository vocabularyRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PaymentTransactionRepository paymentTransactionRepository;
    @Autowired private StoreSubscriptionRepository storeSubscriptionRepository;

    private AccountDataPurgeService service() {
        return new AccountDataPurgeService(userRepository, vocabularyRepository, jdbc,
                mock(StoredFileStore.class), mock(AccountIdentityAnonymizer.class), paymentTransactionRepository,
                storeSubscriptionRepository);
    }

    @Test
    void everyUserReferenceInTheSchemaIsHandled() {
        List<String> columns = jdbc.queryForList("""
                SELECT table_name || '.' || column_name FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND column_name IN ('user_id', 'student_id', 'teacher_id', 'owner_id', 'created_by', 'recipient_id',
                                      'published_by')
                """, String.class);
        String sql = String.join("\n", AccountDataPurgeService.hardDeleteStatements());

        Set<String> unhandled = columns.stream()
                .filter(column -> !NOT_DELETED.contains(column))
                .filter(column -> !sql.contains("FROM " + column.substring(0, column.indexOf('.')) + " WHERE"))
                .filter(column -> !cascadesFromUser(column))
                .filter(column -> !cascadesFromDeletedParent(column, sql))
                .collect(Collectors.toSet());
        assertThat(unhandled).as("tables a hard delete would leave behind or fail on").isEmpty();
    }

    @Test
    void hardDeleteRemovesTheStudentAndTheirDataButKeepsTheWordsTheyWrote() {
        Long student = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'To delete', 'STUDENT', 'LOCAL', 'vi', true, now(), now()) RETURNING id
                """, Long.class, "it-hard-delete-" + UUID.randomUUID() + "@example.test");
        jdbc.update("INSERT INTO user_device_tokens (user_id, token) VALUES (?, ?)", student, "tok-" + UUID.randomUUID());
        jdbc.update("INSERT INTO notifications (user_id, title, type, is_read, created_at) VALUES (?, 'Hi', 'SYSTEM', false, now())",
                student);
        jdbc.update("""
                INSERT INTO student_stats (student_id, current_streak, longest_streak, streak_freeze_count, total_study_minutes,
                    total_xp, updated_at) VALUES (?, 1, 1, 0, 5, 10, now())
                """, student);
        Long finalSession = jdbc.queryForObject("""
                INSERT INTO placement_test_sessions (student_id, purpose, roadmap_version, current_question_index, started_at, last_activity_at, is_completed)
                VALUES (?, 'FINAL', 1, 25, now(), now(), true) RETURNING id
                """, Long.class, student);
        jdbc.update("""
                INSERT INTO course_assessments (student_id, roadmap_version, session_id, status, cefr_after, skills, recommendation, completed_at)
                VALUES (?, 1, ?, 'PENDING', 'B1', '{"items":[]}'::jsonb, '{}'::jsonb, now())
                """, student, finalSession);
        Long exercise = jdbc.queryForObject("SELECT id FROM skill_exercises ORDER BY id LIMIT 1", Long.class);
        jdbc.update("""
                INSERT INTO skill_exercise_attempts (exercise_id, student_id, attempt_no, status, started_at)
                VALUES (?, ?, 1, 'IN_PROGRESS', now())
                """, exercise, student);
        Long word = jdbc.queryForObject("""
                INSERT INTO vocabulary (topic_id, word, ipa_transcription, cefr_level, definition_vi, audio_us_url,
                    example_sentences_json, status, created_by, created_at)
                VALUES (1, ?, '/x/', 'A1', 'x', 'https://example.test/x.mp3', '[]'::jsonb, 'DRAFT', ?, now()) RETURNING id
                """, Long.class, "it-word-" + UUID.randomUUID(), student);

        service().hardDelete(student);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, student)).isZero();
        for (String table : List.of("user_device_tokens", "notifications")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, student))
                    .as(table).isZero();
        }
        for (String table : List.of("student_stats", "skill_exercise_attempts", "course_assessments", "placement_test_sessions")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE student_id = ?", Integer.class, student))
                    .as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT created_by FROM vocabulary WHERE id = ?", Long.class, word)).isNull();
    }

    @Test
    void purgeDeletesCourseAssessmentsAndSessionsWhileKeepingAnonymizedUserRow() {
        Long student = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active, created_at, updated_at)
                VALUES (?, 'x', 'To purge', 'STUDENT', 'LOCAL', 'vi', false, now(), now()) RETURNING id
                """, Long.class, "it-purge-" + UUID.randomUUID() + "@example.test");
        Long finalSession = jdbc.queryForObject("""
                INSERT INTO placement_test_sessions (student_id, purpose, roadmap_version, current_question_index, started_at, last_activity_at, is_completed)
                VALUES (?, 'FINAL', 2, 25, now(), now(), true) RETURNING id
                """, Long.class, student);
        jdbc.update("""
                INSERT INTO course_assessments (student_id, roadmap_version, session_id, status, cefr_after, skills, recommendation, completed_at)
                VALUES (?, 2, ?, 'PENDING', 'B1', '{"items":[]}'::jsonb, '{}'::jsonb, now())
                """, student, finalSession);

        Long reviewSession = jdbc.queryForObject("""
                INSERT INTO vocabulary_review_sessions (student_id, word_count, exercise_count, started_at)
                VALUES (?, 1, 1, now()) RETURNING id
                """, Long.class, student);
        jdbc.update("""
                INSERT INTO vocabulary_review_words (session_id, vocabulary_id, status_before, planned_exercises)
                VALUES (?, (SELECT MIN(id) FROM vocabulary), 'NEW', 1)
                """, reviewSession);

        service().purge(student);
        userRepository.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, student)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM course_assessments WHERE student_id = ?", Integer.class, student)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM placement_test_sessions WHERE student_id = ?", Integer.class, student)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vocabulary_review_sessions WHERE student_id = ?",
                Integer.class, student)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM vocabulary_review_words WHERE session_id = ?",
                Integer.class, reviewSession)).isZero();
    }

    private boolean cascadesFromUser(String column) {
        String table = column.substring(0, column.indexOf('.'));
        String name = column.substring(column.indexOf('.') + 1);
        Integer cascading = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.referential_constraints rc
                JOIN information_schema.key_column_usage kcu ON kcu.constraint_name = rc.constraint_name
                JOIN information_schema.constraint_column_usage ccu ON ccu.constraint_name = rc.constraint_name
                WHERE kcu.table_name = ? AND kcu.column_name = ? AND ccu.table_name = 'users'
                  AND rc.delete_rule IN ('CASCADE', 'SET NULL')
                """, Integer.class, table, name);
        return cascading != null && cascading > 0;
    }

    /** A row whose parent is deleted by the purge goes with it, e.g. vocabulary_review_words through its session. */
    private boolean cascadesFromDeletedParent(String column, String sql) {
        String table = column.substring(0, column.indexOf('.'));
        List<String> parents = jdbc.queryForList("""
                SELECT DISTINCT ccu.table_name FROM information_schema.referential_constraints rc
                JOIN information_schema.key_column_usage kcu ON kcu.constraint_name = rc.constraint_name
                JOIN information_schema.constraint_column_usage ccu ON ccu.constraint_name = rc.constraint_name
                JOIN information_schema.columns c ON c.table_name = kcu.table_name AND c.column_name = kcu.column_name
                WHERE kcu.table_name = ? AND rc.delete_rule = 'CASCADE' AND c.is_nullable = 'NO'
                """, String.class, table);
        return parents.stream().anyMatch(parent -> sql.contains("FROM " + parent + " WHERE"));
    }
}
