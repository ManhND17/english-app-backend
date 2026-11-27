package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.question.Question;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class PlacementQuestionBankMigrationTest {

    private static final Pattern ITEM = Pattern.compile(
            "\\('(?<level>A1|A2|B1|B2|C1|C2)', "
                    + "'(?<skill>VOCABULARY|GRAMMAR|READING|LISTENING|PRONUNCIATION)', "
                    + "'(?<type>MULTIPLE_CHOICE|FILL_BLANK|READING_COMPREHENSION|LISTENING|PRONUNCIATION)', "
                    + "\\$json\\$(?<content>.*?)\\$json\\$::jsonb, NULL, "
                    + "'(?<answer>(?:[^']|'')*)', (?<timeout>\\d+), (?<difficulty>\\d+\\.\\d+), "
                    + "(?<active>true|false), CURRENT_TIMESTAMP\\)",
            Pattern.DOTALL);

    private static final String CURATED = "V78__curate_placement_question_bank.sql";

    private static final List<String> EXPANSIONS = List.of(
            "V146__expand_placement_bank_vocabulary.sql",
            "V147__expand_placement_bank_grammar.sql",
            "V148__expand_placement_bank_reading.sql",
            "V149__expand_placement_bank_listening.sql",
            "V150__expand_placement_bank_pronunciation.sql");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PlacementQuestionQualityValidator validator =
            new PlacementQuestionQualityValidator(objectMapper);

    @Test
    void everyCuratedItemPassesThePublicationGate() throws Exception {
        String migration = migration(CURATED);
        Set<String> fingerprints = new HashSet<>();
        Map<String, Integer> byLevelAndSkill = new HashMap<>();
        int total = passPublicationGate(migration, fingerprints, byLevelAndSkill);

        assertThat(total).isEqualTo(150);
        assertThat(fingerprints).hasSize(150);
        for (CefrLevel level : CefrLevel.values()) {
            for (Skill skill : Skill.values()) {
                assertThat(byLevelAndSkill.get(level + "|" + skill))
                        .as("%s %s item count", level, skill)
                        .isEqualTo(5);
            }
        }
        assertThat(migration).contains(
                "SET is_active = false",
                "COALESCE(content_json->>'source', '') <> 'NEXLINGO_ORIGINAL'",
                "soundhelix.com");
        assertThat(migration).doesNotContain(
                "Marta said that she ___ tired",
                "intended to ___ employees to use public transport",
                "clear without ___ the complexity",
                "Were it not for\",\"Had it not been for",
                "whereas the revised model ___");
    }

    @Test
    void expandedBankItemsPassThePublicationGateWithoutDuplicates() throws Exception {
        Set<String> fingerprints = new HashSet<>();
        Map<String, Integer> byLevelAndSkill = new HashMap<>();
        passPublicationGate(migration(CURATED), fingerprints, byLevelAndSkill);
        for (String expansion : EXPANSIONS) {
            assertThat(passPublicationGate(migration(expansion), fingerprints, byLevelAndSkill))
                    .as("items in %s", expansion)
                    .isEqualTo(70);
        }

        assertThat(fingerprints).hasSize(500);
        Map<CefrLevel, Integer> perSkill = new EnumMap<>(Map.of(
                CefrLevel.A1, 15, CefrLevel.A2, 20, CefrLevel.B1, 20,
                CefrLevel.B2, 20, CefrLevel.C1, 15, CefrLevel.C2, 10));
        for (CefrLevel level : CefrLevel.values()) {
            for (Skill skill : Skill.values()) {
                assertThat(byLevelAndSkill.get(level + "|" + skill))
                        .as("%s %s item count", level, skill)
                        .isEqualTo(perSkill.get(level));
            }
        }
    }

    /** Listening rows must be staged for audio generation; every other row must pass the activation gate. */
    private int passPublicationGate(String migration, Set<String> fingerprints,
                                    Map<String, Integer> byLevelAndSkill) throws Exception {
        Matcher matcher = ITEM.matcher(migration);
        int total = 0;
        while (matcher.find()) {
            total++;
            CefrLevel level = CefrLevel.valueOf(matcher.group("level"));
            Skill skill = Skill.valueOf(matcher.group("skill"));
            QuestionType type = QuestionType.valueOf(matcher.group("type"));
            boolean active = Boolean.parseBoolean(matcher.group("active"));
            Question question = Question.builder()
                    .id((long) fingerprints.size() + 1)
                    .cefrLevel(level)
                    .skill(skill)
                    .questionType(type)
                    .contentJson(matcher.group("content"))
                    .correctAnswer(matcher.group("answer").replace("''", "'"))
                    .timeoutSeconds(Integer.parseInt(matcher.group("timeout")))
                    .difficultyIndex(new BigDecimal(matcher.group("difficulty")))
                    .isActive(active)
                    .build();

            JsonNode content = objectMapper.readTree(question.getContentJson());
            assertThat(content.path("source").asText()).isEqualTo("NEXLINGO_ORIGINAL");
            assertThat(content.path("contentVersion").asText()).isNotBlank();
            String fingerprint = switch (type) {
                case MULTIPLE_CHOICE, FILL_BLANK -> content.path("question").asText();
                case READING_COMPREHENSION -> content.path("passage").asText()
                        + "|" + content.path("question").asText();
                case LISTENING -> content.path("transcript").asText()
                        + "|" + content.path("question").asText();
                case PRONUNCIATION -> content.path("referenceText").asText();
            };
            assertThat(fingerprints.add(fingerprint.toLowerCase()))
                    .as("duplicate placement item: %s", fingerprint)
                    .isTrue();
            if (type == QuestionType.LISTENING) {
                assertThat(active).isFalse();
                assertThat(validator.isApprovedPendingAudio(question)).isTrue();
                validator.validateListeningContent(question);
            } else {
                assertThat(active).isTrue();
                validator.validateForActivation(question);
            }
            byLevelAndSkill.merge(level + "|" + skill, 1, Integer::sum);
        }
        return total;
    }

    private String migration(String file) throws Exception {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream("db/migration/" + file)) {
            assertThat(stream).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
