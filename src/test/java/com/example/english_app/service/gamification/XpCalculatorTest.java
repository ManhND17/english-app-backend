package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class XpCalculatorTest {

    private static final MinigameXpConfig DEFAULTS = MinigameXpConfig.DEFAULT;

    @Test
    void correctAnswerEarnsTheGameTypeBaseXp() {
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.MATCHING_FLASH, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.LISTEN_CHOOSE, 10, true)).isEqualTo((short) 10);
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.WORD_SCRAMBLE, 10, true)).isEqualTo((short) 15);
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.FILL_CONTEXT, 10, true)).isEqualTo((short) 20);
    }

    @Test
    void answeringWithinThreeSecondsAddsTheSpeedBonus() {
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.FILL_CONTEXT, 3, true)).isEqualTo((short) 25);
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.FILL_CONTEXT, 4, true)).isEqualTo((short) 20);
    }

    @Test
    void wrongAnswerEarnsNothingEvenWhenFast() {
        assertThat(XpCalculator.answerXp(DEFAULTS, GameType.WORD_SCRAMBLE, 1, false)).isZero();
    }

    @Test
    void usesTheConfiguredAmountsAndThreshold() {
        var custom = new MinigameXpConfig(1, 2, 3, 4, 7, 6);

        assertThat(XpCalculator.answerXp(custom, GameType.MATCHING_FLASH, 10, true)).isEqualTo((short) 1);
        assertThat(XpCalculator.answerXp(custom, GameType.LISTEN_CHOOSE, 10, true)).isEqualTo((short) 2);
        assertThat(XpCalculator.answerXp(custom, GameType.WORD_SCRAMBLE, 10, true)).isEqualTo((short) 3);
        assertThat(XpCalculator.answerXp(custom, GameType.FILL_CONTEXT, 10, true)).isEqualTo((short) 4);
        assertThat(XpCalculator.answerXp(custom, GameType.FILL_CONTEXT, 6, true)).isEqualTo((short) 11);
        assertThat(XpCalculator.answerXp(custom, GameType.FILL_CONTEXT, 7, true)).isEqualTo((short) 4);
    }

    @Test
    void aZeroBonusMeansNoSpeedBonusIsReported() {
        var noBonus = new MinigameXpConfig(10, 10, 15, 20, 0, 3);

        assertThat(noBonus.earnsSpeedBonus(1)).isFalse();
        assertThat(XpCalculator.answerXp(noBonus, GameType.FILL_CONTEXT, 1, true)).isEqualTo((short) 20);
    }
}
