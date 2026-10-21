package com.example.english_app.service.practice;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class GrammarPointCatalogMigrationTest {

    private static final Pattern GRAMMAR_POINT = Pattern.compile(
            "\\('(?<code>[A-Z0-9_]+)',\\s*"
                    + "'(?<nameVi>(?:[^']|'')+)',\\s*"
                    + "'(?<nameEn>(?:[^']|'')+)',\\s*"
                    + "'(?<cefr>A1|A2|B1|B2)',\\s*"
                    + "'(?<summary>(?:[^']|'')+)',\\s*"
                    + "(?<sort>\\d+),\\s*TRUE\\)",
            Pattern.DOTALL);

    @Test
    void catalogContainsThirtyUniqueReviewedEntriesAcrossA1ToB2() throws Exception {
        Matcher matcher = GRAMMAR_POINT.matcher(migration());
        List<CatalogEntry> entries = new ArrayList<>();
        while (matcher.find()) {
            entries.add(new CatalogEntry(
                    matcher.group("code"),
                    matcher.group("nameVi"),
                    matcher.group("nameEn"),
                    matcher.group("cefr"),
                    matcher.group("summary").replace("''", "'"),
                    Integer.parseInt(matcher.group("sort"))));
        }

        assertThat(entries).hasSize(30);
        assertThat(entries).allSatisfy(entry -> {
            assertThat(entry.nameVi()).isNotBlank();
            assertThat(entry.nameEn()).isNotBlank();
            assertThat(entry.summary()).hasSizeGreaterThan(40);
            assertThat(entry.sortOrder()).isPositive();
            assertThat(entry.sortOrder() % 10).isZero();
        });

        Set<String> codes = new HashSet<>();
        Map<String, Integer> countByCefr = new HashMap<>();
        entries.forEach(entry -> {
            assertThat(codes.add(entry.code())).as("duplicate grammar code %s", entry.code()).isTrue();
            countByCefr.merge(entry.cefr(), 1, Integer::sum);
        });
        assertThat(countByCefr).containsOnly(
                Map.entry("A1", 8),
                Map.entry("A2", 7),
                Map.entry("B1", 9),
                Map.entry("B2", 6));
        assertThat(codes).contains(
                "PRESENT_SIMPLE", "ARTICLES", "PAST_SIMPLE", "COMPARATIVES",
                "PRESENT_PERFECT", "CONDITIONAL_1", "PASSIVE_VOICE");
    }

    @Test
    void migrationAddsTheConcurrencyAndPublicationAuditBoundaries() throws Exception {
        String migration = migration();

        assertThat(migration).contains(
                "ADD COLUMN lock_version BIGINT NOT NULL DEFAULT 0",
                "ADD COLUMN published_by BIGINT",
                "fk_skill_exercise_published_by",
                "ON DELETE SET NULL",
                "CREATE UNIQUE INDEX uk_skill_exercise_next_version",
                "WHERE previous_version_id IS NOT NULL");
    }

    private String migration() throws Exception {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(
                "db/migration/V90__skill_practice_foundation_and_grammar_catalog.sql")) {
            assertThat(stream).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record CatalogEntry(
            String code,
            String nameVi,
            String nameEn,
            String cefr,
            String summary,
            int sortOrder) {
    }
}
