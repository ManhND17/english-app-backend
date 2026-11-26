package com.example.english_app.integration;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import com.example.english_app.repository.subscription.SubscriptionPlanRepository;
import com.example.english_app.service.subscription.PlanDescriptionTemplate;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** V141 on the descriptions Flyway really seeded and on text an admin has edited. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class PlanDescriptionMigrationPostgresIntegrationTest {

    private static final String SENTENCE = "Bạn có thể hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.";
    private static final Path MIGRATION = Path.of("src", "main", "resources", "db", "migration",
            "V141__plan_descriptions_tutor_sentence.sql");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private JdbcTemplate jdbc;
    @Autowired private SubscriptionPlanRepository plans;

    @Test
    void everySeededDescriptionGotTheSentenceOnceAndItRendersWithThePlansLimit() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT name, description FROM subscription_plans WHERE description IS NOT NULL");

        assertThat(rows).isNotEmpty();
        for (Map<String, Object> row : rows) {
            String description = (String) row.get("description");
            assertThat(description).as(row.get("name").toString()).endsWith(SENTENCE);
            assertThat(description.indexOf(SENTENCE)).isEqualTo(description.lastIndexOf(SENTENCE));
        }
        SubscriptionPlan basic = plans.findByName(PlanName.BASIC).orElseThrow();
        basic.setTutorDailyLimit(20);
        assertThat(PlanDescriptionTemplate.render(basic)).endsWith("Bạn có thể hỏi gia sư AI 20 câu mỗi ngày.");
    }

    @Test
    void runningItAgainChangesNothing() throws IOException {
        List<Map<String, Object>> before = jdbc.queryForList(
                "SELECT name, description FROM subscription_plans ORDER BY name");

        jdbc.execute(Files.readString(MIGRATION, StandardCharsets.UTF_8));

        assertThat(jdbc.queryForList("SELECT name, description FROM subscription_plans ORDER BY name"))
                .isEqualTo(before);
    }

    @Test
    void textAnAdminLeftWithoutAFinalFullStopStillReadsAsTwoSentences() throws IOException {
        jdbc.update("UPDATE subscription_plans SET description = 'Gói miễn phí  ' WHERE name = 'BASIC'");

        jdbc.execute(Files.readString(MIGRATION, StandardCharsets.UTF_8));

        assertThat(jdbc.queryForObject("SELECT description FROM subscription_plans WHERE name = 'BASIC'",
                String.class)).isEqualTo("Gói miễn phí. " + SENTENCE);
    }

    @Test
    void aDescriptionThatAlreadyMentionsTheTutorIsLeftAlone() throws IOException {
        jdbc.update("UPDATE subscription_plans SET description = 'Hỏi gia sư AI thoải mái.' WHERE name = 'BASIC'");

        jdbc.execute(Files.readString(MIGRATION, StandardCharsets.UTF_8));

        assertThat(jdbc.queryForObject("SELECT description FROM subscription_plans WHERE name = 'BASIC'",
                String.class)).isEqualTo("Hỏi gia sư AI thoải mái.");
    }
}
