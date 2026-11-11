package com.example.english_app.service.systemsetting.config;

import com.example.english_app.entity.enums.ReviewRating;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The defaults must reproduce the amounts that were hard-coded before the formulas became configurable. */
class SettingConfigFormulaTest {

    @Test
    void reviewDefaultsKeepTheOriginalAmountsPerRating() {
        var config = ReviewXpConfig.DEFAULT;

        assertThat(config.xpFor(ReviewRating.AGAIN)).isZero();
        assertThat(config.xpFor(ReviewRating.HARD)).isEqualTo(2);
        assertThat(config.xpFor(ReviewRating.FAIR)).isEqualTo(4);
        assertThat(config.xpFor(ReviewRating.GOOD)).isEqualTo(5);
        assertThat(config.xpFor(ReviewRating.EASY)).isEqualTo(8);
    }

    @Test
    void reviewUsesTheConfiguredAmounts() {
        var config = new ReviewXpConfig(1, 2, 3, 4, 5);

        assertThat(config.xpFor(ReviewRating.AGAIN)).isEqualTo(1);
        assertThat(config.xpFor(ReviewRating.EASY)).isEqualTo(5);
    }

    @Test
    void pronunciationDefaultsKeepTheOriginalTiers() {
        var config = PronunciationXpConfig.DEFAULT;

        assertThat(config.tierXp(null)).isZero();
        assertThat(config.tierXp((short) 39)).isZero();
        assertThat(config.tierXp((short) 40)).isEqualTo(10);
        assertThat(config.tierXp((short) 59)).isEqualTo(10);
        assertThat(config.tierXp((short) 60)).isEqualTo(15);
        assertThat(config.tierXp((short) 79)).isEqualTo(15);
        assertThat(config.tierXp((short) 80)).isEqualTo(20);
        assertThat(config.tierXp((short) 100)).isEqualTo(20);
    }

    @Test
    void pronunciationTiersFollowTheConfiguredThresholds() {
        var config = new PronunciationXpConfig(50, 70, 90, 1, 2, 3, 50);

        assertThat(config.tierXp((short) 49)).isZero();
        assertThat(config.tierXp((short) 50)).isEqualTo(1);
        assertThat(config.tierXp((short) 70)).isEqualTo(2);
        assertThat(config.tierXp((short) 89)).isEqualTo(2);
        assertThat(config.tierXp((short) 90)).isEqualTo(3);
    }

    @Test
    void speakingDefaultsKeepTheOriginalFormula() {
        var config = SpeakingXpConfig.DEFAULT;

        assertThat(config.xpFor(false, 0)).isEqualTo((short) 30);
        assertThat(config.xpFor(false, 1)).isEqualTo((short) 28);
        assertThat(config.xpFor(false, 5)).isEqualTo((short) 20);
        assertThat(config.xpFor(false, 9)).isEqualTo((short) 20);
        assertThat(config.xpFor(true, 0)).isEqualTo((short) 10);
        assertThat(config.xpFor(true, 3)).isEqualTo((short) 10);
    }

    @Test
    void speakingUsesTheConfiguredBaseBonusAndPenalty() {
        var config = new SpeakingXpConfig(40, 20, 5, 7);

        assertThat(config.xpFor(false, 0)).isEqualTo((short) 60);
        assertThat(config.xpFor(false, 2)).isEqualTo((short) 50);
        assertThat(config.xpFor(false, 4)).isEqualTo((short) 40);
        assertThat(config.xpFor(true, 0)).isEqualTo((short) 7);
    }

    @Test
    void minigameDefaultsKeepTheOriginalSpeedRule() {
        var config = MinigameXpConfig.DEFAULT;

        assertThat(config.earnsSpeedBonus(3)).isTrue();
        assertThat(config.earnsSpeedBonus(4)).isFalse();
    }
}
