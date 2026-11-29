package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ScenarioReviewStatus;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import jakarta.persistence.EntityManager;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V71/V72 against a real database: private scenarios never leak into system queries. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class CustomScenarioPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private SpeakingScenarioRepository scenarios;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManager entityManager;
    private Long owner;
    private Long other;
    private Short topicId;

    @BeforeEach
    void createUsers() {
        owner = user("owner");
        other = user("other");
        topicId = jdbc.queryForObject("SELECT min(id) FROM topics", Short.class);
    }

    @Test
    void scenarioIdsAreIntegersAndPlansHaveLimits() {
        assertThat(jdbc.queryForList("""
                SELECT data_type FROM information_schema.columns
                WHERE (table_name, column_name) IN (('speaking_scenarios','id'),
                      ('speaking_sessions','scenario_id'), ('speaking_start_requests','scenario_id'))
                """, String.class)).containsOnly("integer").hasSize(3);
        assertThat(jdbc.queryForObject(
                "SELECT custom_scenario_limit FROM subscription_plans WHERE name = 'BASIC'", Integer.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject(
                "SELECT custom_session_turn_limit FROM subscription_plans WHERE name = 'PREMIUM'", Integer.class))
                .isEqualTo(20);
        assertThat(jdbc.queryForObject(
                "SELECT description FROM subscription_plans WHERE name = 'PREMIUM'", String.class))
                .contains("20 kịch bản");
    }

    @Test
    void privateScenarioStaysOutOfLibraryRoadmapAndAssignments() {
        String marker = "it-" + UUID.randomUUID();
        SpeakingScenario system = scenarios.saveAndFlush(scenario(marker + " system", null));
        SpeakingScenario mine = scenarios.saveAndFlush(scenario(marker + " mine", owner));

        assertThat(mine.getCreatedAt()).isNotNull();
        assertThat(scenarios.filterScenarios(false, null, marker, null, false, null, null, null, null, PageRequest.of(0, 10)))
                .extracting(SpeakingScenario::getId).containsExactly(system.getId());
        assertThat(scenarios.filterScenarios(true, null, marker, null, false, null, null, null, null, PageRequest.of(0, 10)))
                .extracting(SpeakingScenario::getId).containsExactly(mine.getId());
        assertThat(scenarios.findActiveIdsForRoadmap(CefrLevel.A2, topicId))
                .contains(system.getId()).doesNotContain(mine.getId());
        assertThat(scenarios.existsByIdAndOwnerIdIsNullAndReviewStatus(system.getId(), ScenarioReviewStatus.APPROVED)).isTrue();
        assertThat(scenarios.existsByIdAndOwnerIdIsNullAndReviewStatus(mine.getId(), ScenarioReviewStatus.APPROVED)).isFalse();
        assertThat(scenarios.findByIdAndOwnerIdIsNull(mine.getId())).isEmpty();
    }

    @Test
    void ownerQueriesSkipDeletedScenariosAndOtherLearners() {
        SpeakingScenario kept = scenarios.saveAndFlush(scenario("Ordering dinner", owner));
        SpeakingScenario deleted = scenario("Old scenario", owner);
        deleted.setDeletedAt(LocalDateTime.now());
        scenarios.saveAndFlush(deleted);
        scenarios.saveAndFlush(scenario("Ordering dinner", other));
        entityManager.clear();

        assertThat(scenarios.countByOwnerIdAndDeletedAtIsNull(owner)).isEqualTo(1);
        assertThat(scenarios.findByOwnerIdAndDeletedAtIsNull(owner, PageRequest.of(0, 10)))
                .extracting(SpeakingScenario::getId).containsExactly(kept.getId());
        assertThat(scenarios.findByIdAndOwnerIdAndDeletedAtIsNull(kept.getId(), other)).isEmpty();
        assertThat(scenarios.findByIdAndOwnerIdAndDeletedAtIsNull(deleted.getId(), owner)).isEmpty();
        assertThat(scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndDeletedAtIsNull(owner, "ordering DINNER")).isTrue();
        assertThat(scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndIdNotAndDeletedAtIsNull(
                owner, "Ordering dinner", kept.getId())).isFalse();
        assertThat(scenarios.existsByOwnerIdAndTitleEnIgnoreCaseAndDeletedAtIsNull(owner, "Old scenario")).isFalse();
    }

    private SpeakingScenario scenario(String title, Long ownerId) {
        return SpeakingScenario.builder()
                .titleEn(title).titleVi(title)
                .contextDescription("A busy restaurant.")
                .aiRoleName("Marco, a waiter")
                .aiSystemPrompt("")
                .goalDescription("Order a main dish")
                .hintPhrasesJson("[]")
                .cefrLevel(CefrLevel.A2)
                .topic(entityManager.getReference(Topic.class, topicId))
                .isActive(true)
                .ownerId(ownerId)
                .build();
    }

    private Long user(String name) {
        return jdbc.queryForObject("""
                INSERT INTO users (email, password_hash, full_name, role, provider, locale, is_active,
                    created_at, updated_at)
                VALUES (?, 'x', ?, 'STUDENT', 'LOCAL', 'vi', true, now(), now())
                RETURNING id
                """, Long.class, "it-scenario-" + name + "-" + UUID.randomUUID() + "@example.test", name);
    }
}
