package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnswerMatcherTest {

    @Test
    void choiceGamesCompareOptionKeys() {
        assertThat(AnswerMatcher.matches(GameType.MATCHING_FLASH, "B", "B")).isTrue();
        assertThat(AnswerMatcher.matches(GameType.LISTEN_CHOOSE, " b ", "B")).isTrue();
        assertThat(AnswerMatcher.matches(GameType.LISTEN_CHOOSE, "C", "B")).isFalse();
    }

    @Test
    void typedGamesIgnoreCaseExtraSpacesAndCurlyQuotes() {
        assertThat(AnswerMatcher.matches(GameType.WORD_SCRAMBLE, "  Check   In ", "check in")).isTrue();
        assertThat(AnswerMatcher.matches(GameType.FILL_CONTEXT, "don’t", "don't")).isTrue();
        assertThat(AnswerMatcher.matches(GameType.FILL_CONTEXT, "travel", "travelled")).isFalse();
    }

    @Test
    void missingAnswerIsWrong() {
        assertThat(AnswerMatcher.matches(GameType.WORD_SCRAMBLE, null, "luggage")).isFalse();
    }
}
