package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.ExerciseItemType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static com.example.english_app.entity.enums.ExerciseItemType.ERROR_CORRECTION;
import static com.example.english_app.entity.enums.ExerciseItemType.FILL_BLANK;
import static com.example.english_app.entity.enums.ExerciseItemType.MATCHING;
import static com.example.english_app.entity.enums.ExerciseItemType.MULTIPLE_CHOICE;
import static com.example.english_app.entity.enums.ExerciseItemType.ORDERING;
import static com.example.english_app.entity.enums.ExerciseItemType.TRUE_FALSE_NG;
import static org.assertj.core.api.Assertions.assertThat;

class ExerciseGraderTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void choicesCompareKeysIgnoringCaseAndSpaces() {
        assertThat(grade(MULTIPLE_CHOICE, " b ", "B")).isTrue();
        assertThat(grade(MULTIPLE_CHOICE, "C", "B")).isFalse();
        assertThat(grade(TRUE_FALSE_NG, "false", "FALSE")).isTrue();
        assertThat(grade(TRUE_FALSE_NG, "not given", "NOT_GIVEN")).isTrue();
        assertThat(grade(TRUE_FALSE_NG, "TRUE", "NOT_GIVEN")).isFalse();
    }

    @Test
    void typedAnswersIgnoreCaseSpacesCurlyQuotesAndAFinalFullStop() {
        assertThat(grade(FILL_BLANK, "  Goes ", "goes")).isTrue();
        assertThat(grade(FILL_BLANK, "goes.", "goes")).isTrue();
        assertThat(grade(ERROR_CORRECTION, "doesn’t", "doesn't")).isTrue();
        assertThat(grade(FILL_BLANK, "go", "goes")).isFalse();
    }

    @Test
    void typedAnswersAcceptTheAlternatives() {
        JsonNode accepted = JSON.createArrayNode().add("does not").add("Waterfalls");

        assertThat(ExerciseGrader.isCorrect(ERROR_CORRECTION, "Does  not", "doesn't", accepted)).isTrue();
        assertThat(ExerciseGrader.isCorrect(FILL_BLANK, "waterfalls", "waterfall", accepted)).isTrue();
        assertThat(ExerciseGrader.isCorrect(FILL_BLANK, "river", "waterfall", accepted)).isFalse();
        // Alternatives are for typed items only.
        assertThat(ExerciseGrader.isCorrect(MULTIPLE_CHOICE, "does not", "B", accepted)).isFalse();
    }

    @Test
    void orderingComparesTheWholeSentence() {
        assertThat(grade(ORDERING, "I  usually get up at 7.", "I usually get up at 7")).isTrue();
        assertThat(grade(ORDERING, "Usually I get up at 7", "I usually get up at 7")).isFalse();
    }

    @Test
    void matchingIsASetOfPairsAndOneWrongPairFailsTheItem() {
        assertThat(grade(MATCHING, "3-b, 1-C,2-a", "1-c,2-a,3-b")).isTrue();
        assertThat(grade(MATCHING, "1-c,2-b,3-a", "1-c,2-a,3-b")).isFalse();
        assertThat(grade(MATCHING, "1-c,2-a", "1-c,2-a,3-b")).isFalse();
    }

    @Test
    void blankIsWrong() {
        assertThat(grade(FILL_BLANK, null, "goes")).isFalse();
        assertThat(grade(MULTIPLE_CHOICE, "  ", "B")).isFalse();
    }

    @Test
    void scoreIsRoundedPercent() {
        assertThat(ExerciseGrader.score(4, 6)).isEqualTo((short) 67);
        assertThat(ExerciseGrader.score(6, 6)).isEqualTo((short) 100);
        assertThat(ExerciseGrader.score(0, 5)).isEqualTo((short) 0);
    }

    private static boolean grade(ExerciseItemType type, String answer, String expected) {
        return ExerciseGrader.isCorrect(type, answer, expected, null);
    }
}
