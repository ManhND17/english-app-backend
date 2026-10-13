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

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PlacementQuestionQualityValidator validator =
            new PlacementQuestionQualityValidator(objectMapper);

    @Test
    void everyCuratedItemPassesThePublicationGate() throws Exception {
        String migration = migration();
        Matcher matcher = ITEM.matcher(migration);
        int total = 0;
        Map<CefrLevel, Integer> listeningByLevel = new EnumMap<>(CefrLevel.class);
        Map<String, Integer> byLevelAndSkill = new HashMap<>();
        Set<String> fingerprints = new HashSet<>();

        while (matcher.find()) {
            total++;
            CefrLevel level = CefrLevel.valueOf(matcher.group("level"));
            Skill skill = Skill.valueOf(matcher.group("skill"));
            QuestionType type = QuestionType.valueOf(matcher.group("type"));
            boolean active = Boolean.parseBoolean(matcher.group("active"));
            Question question = Question.builder()
                    .id((long) total)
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
                listeningByLevel.merge(level, 1, Integer::sum);
            } else {
                assertThat(active).isTrue();
                validator.validateForActivation(question);
            }
            byLevelAndSkill.merge(level + "|" + skill, 1, Integer::sum);
        }

        assertThat(total).isEqualTo(150);
        assertThat(fingerprints).hasSize(150);
        assertThat(listeningByLevel).containsOnly(
                Map.entry(CefrLevel.A1, 5),
                Map.entry(CefrLevel.A2, 5),
                Map.entry(CefrLevel.B1, 5),
                Map.entry(CefrLevel.B2, 5),
                Map.entry(CefrLevel.C1, 5),
                Map.entry(CefrLevel.C2, 5));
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

    private String migration() throws Exception {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(
                "db/migration/V78__curate_placement_question_bank.sql")) {
            assertThat(stream).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
