package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class XpCalculatorTest {

    @Test
    void correctAnswerEarnsTheGameTypeBaseXp() {
        assertThat(XpCalculator.answerXp(GameType.MATCHING_FLASH, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(GameType.LISTEN_CHOOSE, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(GameType.WORD_SCRAMBLE, 10, true)).isEqualTo((short) 15);
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 10, true)).isEqualTo((short) 20);
    }

    @Test
    void answeringWithinThreeSecondsAddsTheSpeedBonus() {
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 3, true)).isEqualTo((short) 25);
        assertThat(XpCalculator.answerXp(GameType.FILL_CONTEXT, 4, true)).isEqualTo((short) 20);
    }

    @Test
    void wrongAnswerEarnsNothingEvenWhenFast() {
        assertThat(XpCalculator.answerXp(GameType.WORD_SCRAMBLE, 1, false)).isZero();
    }
}
