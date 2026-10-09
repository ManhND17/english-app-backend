package com.example.english_app.integration;

import com.example.english_app.entity.adaptive.RoadmapVersion;
import com.example.english_app.repository.adaptive.RoadmapVersionRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The entity mapping (jsonb column, unique key) against the real V70 table. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class RoadmapVersionRepositoryPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private RoadmapVersionRepository repository;
    @Autowired private JdbcTemplate jdbc;
    private Long studentId;

    @BeforeEach
    void createStudent() {
        studentId = jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', 'IT roadmap history', 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-roadmap-" + UUID.randomUUID() + "@example.test");
    }

    @Test
    void retakeKeepsTheOldRoadmapReadable() {
        LocalDateTime now = LocalDateTime.now();
        repository.saveAndFlush(version(1, "{\"totalWeeks\":1}", now));

        repository.findByStudentIdAndSupersededAtIsNull(studentId).forEach(v -> v.setSupersededAt(now.plusDays(1)));
        repository.saveAndFlush(version(2, "{\"totalWeeks\":2}", now.plusDays(1)));

        assertThat(repository.existsByStudentIdAndRoadmapVersion(studentId, 1)).isTrue();
        assertThat(repository.findByStudentIdOrderByRoadmapVersionDesc(studentId))
                .extracting(RoadmapVersion::getRoadmapVersion).containsExactly(2, 1);
        assertThat(repository.findByStudentIdAndRoadmapVersion(studentId, 1)).get().satisfies(v -> {
            assertThat(v.getRoadmapJson()).contains("totalWeeks");
            assertThat(v.getSupersededAt()).isNotNull();
        });
        assertThat(repository.findByStudentIdAndSupersededAtIsNull(studentId))
                .extracting(RoadmapVersion::getRoadmapVersion).containsExactly(2);
    }

    private RoadmapVersion version(int number, String json, LocalDateTime generatedAt) {
        return RoadmapVersion.builder().studentId(studentId).roadmapVersion(number).roadmapJson(json)
                .cefrLevel("A2").generatedAt(generatedAt).build();
    }
}
