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

/** Admin hard delete against the real schema: every table that points at a user is cleared, then the user row. */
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

    /**
     * Columns pointing at a user that the hard delete does not delete rows from, and why: classroom ownership is
     * refused before deleting (AdminUserService), authored content keeps living without an author.
     */
    private static final Set<String> NOT_DELETED = Set.of(
            "classes.teacher_id", "assignments.teacher_id", "teaching_materials.teacher_id",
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
        for (String table : List.of("student_stats", "skill_exercise_attempts")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE student_id = ?", Integer.class, student))
                    .as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT created_by FROM vocabulary WHERE id = ?", Long.class, word)).isNull();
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
}
