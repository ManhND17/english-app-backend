package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.repository.practice.GrammarPointRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** V90 catalogue and repository queries against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class GrammarPointPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private GrammarPointRepository grammarPoints;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void seedAndRepositoryExposeThirtyOrderedActivePoints() {
        var all = grammarPoints.findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc();

        assertThat(all).hasSize(30);
        assertThat(all).extracting(point -> point.getCode()).doesNotHaveDuplicates();
        Map<CefrLevel, Long> byLevel = all.stream()
                .collect(Collectors.groupingBy(point -> point.getCefrLevel(), Collectors.counting()));
        assertThat(byLevel).containsOnly(
                Map.entry(CefrLevel.A1, 8L),
                Map.entry(CefrLevel.A2, 7L),
                Map.entry(CefrLevel.B1, 9L),
                Map.entry(CefrLevel.B2, 6L));
        assertThat(grammarPoints.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.B2))
                .extracting(point -> point.getSortOrder())
                .containsExactly((short) 10, (short) 20, (short) 30, (short) 40, (short) 50, (short) 60);
    }

    @Test
    void inactivePointIsExcludedFromBothCatalogueQueries() {
        jdbc.update("UPDATE grammar_points SET is_active = false WHERE code = 'PAST_SIMPLE'");

        assertThat(grammarPoints.findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc())
                .noneMatch(point -> point.getCode().equals("PAST_SIMPLE"));
        assertThat(grammarPoints.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.A2))
                .noneMatch(point -> point.getCode().equals("PAST_SIMPLE"));
    }

    @Test
    void versionHardeningExistsInTheDatabase() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = 'skill_exercises'
                  AND column_name IN ('lock_version', 'published_by')
                """, Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT indexdef FROM pg_indexes
                WHERE schemaname = current_schema() AND tablename = 'skill_exercises'
                  AND indexname = 'uk_skill_exercise_next_version'
                """, String.class)).contains("UNIQUE", "previous_version_id", "IS NOT NULL");
    }
}
