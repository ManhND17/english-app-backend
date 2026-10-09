package com.example.english_app.integration;

import com.example.english_app.config.AdaptiveLearnerProperties;
import com.example.english_app.config.AdaptiveStudyTimeProperties;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.repository.adaptive.LearningEventQueueStore;
import com.example.english_app.service.adaptive.activity.StudyTimeConsumer;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.adaptive.event.LearningEventOutboxService;
import com.example.english_app.service.adaptive.learner.LearnerModelConsumer;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.english_app.service.adaptive.event.LearningEventProcessor;
import com.example.english_app.service.adaptive.event.LearningEventRouter;
import com.example.english_app.service.adaptive.recommendation.TodayPlanInvalidationConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real processor, router and plan-invalidation consumer against Postgres with JPA, so persistence-context
 * side effects (e.g. a bulk update clearing the context) are visible. Mocked repositories cannot catch those.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({LearningEventProcessor.class, LearningEventRouter.class, TodayPlanInvalidationConsumer.class,
        LearningEventQueueStore.class, LearningEventOutboxService.class, LearningActivityEvents.class,
        StudyTimeConsumer.class, AdaptiveStudyTimeProperties.class, LearnerModelConsumer.class,
        LearnerProfileService.class, AdaptiveLearnerProperties.class,
        LearningEventProcessorPostgresIntegrationTest.Json.class})
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LearningEventProcessorPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @TestConfiguration
    static class Json {
        @Bean ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }
    }

    @Autowired private LearningEventProcessor processor;
    @Autowired private LearningActivityEvents activityEvents;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private LearningEventQueueStore queueStore;
    @Autowired private JdbcTemplate jdbc;

    private Long studentId;

    /** A dedicated student per test: other integration tests leave real events on shared students. */
    @BeforeEach
    void createStudent() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT learning event', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-processor-" + UUID.randomUUID() + "@example.test");
    }

    @Test
    void processedEventIsMarkedDoneAndReleasesTheStudentQueue() {
        UUID first = insertPending(studentId, "it-processor-first-" + UUID.randomUUID());
        UUID second = insertPending(studentId, "it-processor-second-" + UUID.randomUUID());
        assertThat(queueStore.claimPending("claim-1", 10, LocalDateTime.now())).contains(first);

        processor.process(first, "claim-1", LocalDateTime.now());

        assertThat(status(first)).isEqualTo("DONE");
        assertThat(jdbc.queryForObject(
                "SELECT correlation_id FROM learning_events WHERE event_id=?", String.class, first)).isNull();
        assertThat(queueStore.claimPending("claim-2", 10, LocalDateTime.now())).contains(second);
    }

    @Test
    void staleClaimDoesNotReprocessACompletedEvent() {
        UUID eventId = insertPending(studentId, "it-processor-stale-" + UUID.randomUUID());
        assertThat(queueStore.claimPending("claim-1", 10, LocalDateTime.now())).contains(eventId);
        processor.process(eventId, "claim-1", LocalDateTime.now());

        processor.process(eventId, "claim-1", LocalDateTime.now());

        assertThat(status(eventId)).isEqualTo("DONE");
    }

    @Test
    void retriedReviewIsRecordedOnceAndReprocessingDoesNotCountStudyTimeTwice() {
        String attemptId = UUID.randomUUID().toString();
        for (int request = 0; request < 2; request++) { // the client retries the same review
            transactionTemplate.executeWithoutResult(status -> activityEvents.vocabularyReviewed(
                    studentId, attemptId, 1L, null, ReviewRating.GOOD));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM learning_events WHERE student_id=?",
                Integer.class, studentId)).isEqualTo(1);
        UUID eventId = jdbc.queryForObject("SELECT event_id FROM learning_events WHERE student_id=?",
                UUID.class, studentId);

        assertThat(queueStore.claimPending("claim-1", 10, LocalDateTime.now())).contains(eventId);
        processor.process(eventId, "claim-1", LocalDateTime.now());
        processor.process(eventId, "claim-1", LocalDateTime.now()); // replayed after completion

        assertThat(status(eventId)).isEqualTo("DONE");
        // No placement yet: the learner model is skipped, study time still counts (10 s estimate) exactly once.
        assertThat(jdbc.queryForObject(
                "SELECT estimated_seconds FROM student_daily_activity WHERE student_id=?",
                Integer.class, studentId)).isEqualTo(10);
    }

    private UUID insertPending(Long studentId, String sourceReference) {
        UUID eventId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO learning_events (
                    event_id, student_id, event_type, source, source_reference,
                    payload, occurred_at, next_retry_at)
                VALUES (?, ?, 'VOCAB_REVIEWED', 'VOCAB_REVIEW', ?,
                    '{"rating":"GOOD"}'::jsonb, now(), now())
                """, eventId, studentId, sourceReference);
        return eventId;
    }

    private String status(UUID eventId) {
        return jdbc.queryForObject(
                "SELECT status FROM learning_events WHERE event_id=?", String.class, eventId);
    }
}
