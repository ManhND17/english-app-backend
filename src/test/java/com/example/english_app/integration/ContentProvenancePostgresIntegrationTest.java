package com.example.english_app.integration;

import com.example.english_app.dto.response.practice.GrammarPointResponse;
import com.example.english_app.entity.content.ContentSource;
import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.repository.content.ContentSourceRepository;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.example.english_app.service.practice.GrammarPointService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V165: every catalogue grammar point cites an existing source, and exercise origins map to seeded sources. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class ContentProvenancePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private GrammarPointRepository grammarPointRepository;
    @Autowired private ContentSourceRepository contentSources;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void everyCatalogueGrammarPointCitesItsLevelSource() {
        List<GrammarPointResponse> points = new GrammarPointService(grammarPointRepository, new ObjectMapper())
                .activeGrammarPoints(null).stream()
                .filter(point -> grammarPointRepository.findById(point.id())
                        .map(entity -> entity.getContentScope() == ContentScope.SYSTEM).orElse(false))
                .toList();

        assertThat(points).hasSizeGreaterThanOrEqualTo(30);
        assertThat(points).allSatisfy(point -> {
            assertThat(point.reference()).as(point.code()).isNotNull();
            if ("CEFRJ_GRAMMAR".equals(point.reference().sourceCode())) {
                assertThat(point.reference().items()).as(point.code()).isNotEmpty()
                        .allSatisfy(item -> assertThat(item.code()).isNotBlank());
            } else {
                assertThat(point.reference().sourceCode()).isEqualTo("PROJECT_AUTHORED");
                assertThat(point.reference().note()).as(point.code()).isNotBlank();
            }
        });
        assertThat(points).filteredOn(point -> point.code().equals("PRESENT_PERFECT")).singleElement()
                .satisfies(point -> assertThat(point.reference().items()).singleElement()
                        .satisfies(item -> {
                            assertThat(item.code()).isEqualTo("TA.PRPF.AFF");
                            assertThat(item.cefrj()).isEqualTo("A2.1");
                            assertThat(item.coreInventory()).isEqualTo("A2-B1");
                        }));
    }

    @Test
    void referenceSourcesAndExerciseOriginsResolveToActiveSources() {
        Map<String, ContentSource> active = contentSources.findByIsActiveTrueOrderBySortOrderAscCodeAsc().stream()
                .collect(Collectors.toMap(ContentSource::getCode, Function.identity()));

        assertThat(active).containsKeys("CEFRJ_GRAMMAR", "CORE_INVENTORY", "EGP", "PROJECT_AUTHORED");
        assertThat(Arrays.stream(ExerciseOrigin.values()).map(ExerciseOrigin::contentSourceCode))
                .allSatisfy(code -> assertThat(active).containsKey(code));
        assertThat(active.values()).allSatisfy(source -> assertThat(source.getAppliesTo()).as(source.getCode())
                .isNotBlank());
    }

    @Test
    void anUnknownReferenceSourceIsRefused() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE grammar_points SET reference_source = 'NOT_A_SOURCE' WHERE code = 'ARTICLES'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
