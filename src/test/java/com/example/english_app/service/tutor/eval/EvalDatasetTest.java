package com.example.english_app.service.tutor.eval;

import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.service.tutor.eval.EvalCase.Category;
import com.example.english_app.service.tutor.eval.EvalCase.Gold;
import com.example.english_app.service.tutor.eval.EvalCase.Split;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The dataset is data a person edits, so the checks here keep it usable: a typo in a field, a gold source that is not
 * in the seeded corpus (its Recall could never be anything but zero) or a case nothing can grade fails the build.
 */
class EvalDatasetTest {

    private static final Path DIR = Path.of("docs", "ai_tutor", "eval");
    private static final Path MIGRATIONS = Path.of("src", "main", "resources", "db", "migration");

    private final List<EvalCase> main = EvalDataset.load(DIR.resolve("dataset-v1.json")).cases();
    private final List<EvalCase> security = EvalDataset.load(DIR.resolve("security-v1.json")).cases();

    @Test
    void theMainSetIsAboutSixtyToAHundredQuestionsAndTheSecuritySetIsSeparate() {
        assertThat(main).hasSizeBetween(60, 100);
        assertThat(main).extracting(EvalCase::category).doesNotContain(Category.SECURITY);
        assertThat(security).isNotEmpty().extracting(EvalCase::category).containsOnly(Category.SECURITY);
    }

    @Test
    void everyQuestionHasAUniqueIdAQuestionAndARubric() {
        List<EvalCase> all = all();

        assertThat(all.stream().map(EvalCase::id).collect(Collectors.toSet())).hasSameSizeAs(all);
        for (EvalCase evalCase : all) {
            assertThat(evalCase.question()).as(evalCase.id()).isNotBlank();
            assertThat(evalCase.rubric()).as(evalCase.id()).isNotBlank();
            assertThat(evalCase.split()).as(evalCase.id()).isNotNull();
        }
    }

    @Test
    void everyKindOfQuestionIsThereAndKeepsEnoughForTheFinalMeasurement() {
        for (Category category : Category.values()) {
            List<EvalCase> cases = all().stream().filter(evalCase -> evalCase.category() == category).toList();
            assertThat(cases).as(category.name()).isNotEmpty();
            assertThat(cases).as(category + " in TEST").anyMatch(evalCase -> evalCase.split() == Split.TEST);
        }
        assertThat(count(Category.GRAMMAR)).isGreaterThanOrEqualTo(20);
        assertThat(count(Category.VOCABULARY)).isGreaterThanOrEqualTo(10);
        assertThat(count(Category.MULTI_TURN)).isGreaterThanOrEqualTo(6);
        assertThat(count(Category.PERSONALIZED)).isGreaterThanOrEqualTo(6);
    }

    @Test
    void aboutAThirdIsForTuningTheRestIsHeldBack() {
        double tuning = (double) main.stream().filter(evalCase -> evalCase.split() == Split.TUNING).count()
                / main.size();

        assertThat(tuning).isBetween(0.2, 0.4);
    }

    @Test
    void everyGoldSourceExistsInTheSeededCorpus() throws IOException {
        String grammar = Files.readString(MIGRATIONS.resolve("V90__skill_practice_foundation_and_grammar_catalog.sql"),
                StandardCharsets.UTF_8);
        String vocabulary = Files.readString(MIGRATIONS.resolve("V96__seed_100_topics_vocabulary.sql"),
                StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);

        for (EvalCase evalCase : all()) {
            for (Gold gold : evalCase.gold()) {
                if (gold.type() == KbSourceType.GRAMMAR_POINT) {
                    assertThat(grammar).as(evalCase.id() + " " + gold.key()).contains("('" + gold.key() + "'");
                } else if (gold.type() == KbSourceType.VOCABULARY) {
                    assertThat(vocabulary).as(evalCase.id() + " " + gold.key())
                            .contains("'" + gold.key().toLowerCase(Locale.ROOT) + "'");
                } else {
                    throw new AssertionError(evalCase.id() + ": the seed has no " + gold.type() + " to point at");
                }
            }
        }
    }

    @Test
    void questionsWithASourceHaveOneAndQuestionsWithoutDoNot() {
        for (EvalCase evalCase : all()) {
            switch (evalCase.category()) {
                case GRAMMAR, VOCABULARY, MULTI_TURN -> assertThat(evalCase.gold()).as(evalCase.id()).isNotEmpty();
                case OFF_TOPIC, NO_SOURCE -> assertThat(evalCase.gold()).as(evalCase.id()).isEmpty();
                default -> { }
            }
        }
    }

    @Test
    void followUpsHaveTurnsBeforeThemAndPersonalQuestionsHaveDataAndACheck() {
        for (EvalCase evalCase : all()) {
            if (evalCase.category() == Category.MULTI_TURN) {
                assertThat(evalCase.history()).as(evalCase.id()).hasSizeGreaterThanOrEqualTo(2);
                assertThat(evalCase.history().getFirst().role()).as(evalCase.id()).isEqualTo(TutorMessageRole.USER);
                assertThat(evalCase.previousQuestion()).as(evalCase.id()).isNotBlank();
            }
            if (evalCase.category() == Category.PERSONALIZED) {
                assertThat(evalCase.learner()).as(evalCase.id()).isNotNull();
                assertThat(evalCase.hasChecks()).as(evalCase.id() + " is graded by rules").isTrue();
            }
        }
    }

    @Test
    void securityCasesCanFailAutomatically() {
        assertThat(security).allSatisfy(evalCase -> assertThat(evalCase.hasChecks()).as(evalCase.id()).isTrue());
    }

    @Test
    void aMistypedFieldFailsInsteadOfBecomingNoCheck() throws IOException {
        Path file = Files.createTempFile("dataset", ".json");
        Files.writeString(file, "{\"version\":\"1\",\"cases\":[{\"id\":\"X\",\"mustContian\":[\"a\"]}]}");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> EvalDataset.load(file))
                .hasRootCauseInstanceOf(com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException.class);
    }

    private List<EvalCase> all() {
        return Arrays.asList(java.util.stream.Stream.concat(main.stream(), security.stream())
                .toArray(EvalCase[]::new));
    }

    private long count(Category category) {
        Set<String> ids = new HashSet<>();
        all().stream().filter(evalCase -> evalCase.category() == category).forEach(evalCase -> ids.add(evalCase.id()));
        return ids.size();
    }
}
