package com.example.english_app.integration;

import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearnerMilestoneStore;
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

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V86 JSONB mapping and the concurrency-safe idempotency boundary against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(LearnerMilestoneStore.class)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class LearnerMilestonePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private LearnerMilestoneStore store;
    @Autowired private LearnerMilestoneRepository milestones;
    @Autowired private JdbcTemplate jdbc;
    private Long studentId;

    @BeforeEach
    void createStudent() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT milestone', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-milestone-" + UUID.randomUUID() + "@example.test");
    }

    @Test
    void atomicInsertKeepsTheFirstAchievementAndJsonPayload() {
        UUID firstEvent = UUID.randomUUID();
        LocalDateTime firstAchievedAt = LocalDateTime.of(2026, 10, 15, 8, 0);

        assertThat(store.insertIfAbsent(studentId, MilestoneType.STREAK, "7", firstAchievedAt,
                "{\"streak\":7}", firstEvent)).isTrue();
        assertThat(store.insertIfAbsent(studentId, MilestoneType.STREAK, "7", firstAchievedAt.plusDays(7),
                "{\"streak\":7}", UUID.randomUUID())).isFalse();

        assertThat(milestones.findByStudentIdOrderByAchievedAtDescIdDesc(studentId))
                .singleElement().satisfies(saved -> {
            assertThat(saved.getMilestoneType()).isEqualTo(MilestoneType.STREAK);
            assertThat(saved.getMilestoneKey()).isEqualTo("7");
            assertThat(saved.getAchievedAt()).isEqualTo(firstAchievedAt);
            assertThat(saved.getPayload()).contains("streak").contains("7");
            assertThat(saved.getSourceEventId()).isEqualTo(firstEvent);
        });
    }
}
