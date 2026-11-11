package com.example.english_app.service.systemsetting.config;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SettingConfigValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeFactory() {
        factory.close();
    }

    @Test
    void everyDefaultIsValid() {
        for (SettingValue value : List.of(MinigameXpConfig.DEFAULT, ReviewXpConfig.DEFAULT, PronunciationXpConfig.DEFAULT,
                SpeakingXpConfig.DEFAULT, DailyGoalConfig.DEFAULT)) {
            assertThat(validator.validate(value)).as(value.toString()).isEmpty();
        }
    }

    @Test
    void minigameXpRejectsOutOfRangeValues() {
        var negative = new MinigameXpConfig(-1, 10, 15, 20, 5, 3);
        var tooHigh = new MinigameXpConfig(10, 10, 15, 101, 5, 3);
        var thresholdTooLong = new MinigameXpConfig(10, 10, 15, 20, 5, 31);
        var thresholdZero = new MinigameXpConfig(10, 10, 15, 20, 5, 0);

        assertThat(validator.validate(negative)).hasSize(1);
        assertThat(validator.validate(tooHigh)).hasSize(1);
        assertThat(validator.validate(thresholdTooLong)).hasSize(1);
        assertThat(validator.validate(thresholdZero)).hasSize(1);
    }

    @Test
    void minigameXpAcceptsTheBoundaries() {
        assertThat(validator.validate(new MinigameXpConfig(0, 0, 0, 0, 0, 1))).isEmpty();
        assertThat(validator.validate(new MinigameXpConfig(100, 100, 100, 100, 100, 30))).isEmpty();
    }

    @Test
    void missingFieldsAreReportedAsNullViolations() {
        assertThat(validator.validate(new MinigameXpConfig(null, 10, 15, 20, 5, 3))).hasSize(1);
        assertThat(validator.validate(new DailyGoalConfig(null))).hasSize(1);
    }

    @Test
    void reviewXpMustNotDecreaseWithBetterRatings() {
        assertThat(validator.validate(new ReviewXpConfig(0, 4, 3, 5, 8))).hasSize(1);
        assertThat(validator.validate(new ReviewXpConfig(5, 5, 5, 5, 5))).isEmpty();
    }

    @Test
    void pronunciationScoreThresholdsMustAscendStrictly() {
        assertThat(validator.validate(new PronunciationXpConfig(60, 60, 80, 10, 15, 20, 100))).hasSize(1);
        assertThat(validator.validate(new PronunciationXpConfig(40, 90, 80, 10, 15, 20, 100))).hasSize(1);
    }

    @Test
    void pronunciationXpMustNotDecreaseWithBetterScores() {
        assertThat(validator.validate(new PronunciationXpConfig(40, 60, 80, 20, 15, 10, 100))).hasSize(1);
    }

    @Test
    void pronunciationDailyCapMustCoverTheTopTier() {
        assertThat(validator.validate(new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 19))).hasSize(1);
        assertThat(validator.validate(new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 20))).isEmpty();
    }

    @Test
    void speakingXpRejectsOutOfRangeValues() {
        assertThat(validator.validate(new SpeakingXpConfig(201, 10, 2, 10))).hasSize(1);
        assertThat(validator.validate(new SpeakingXpConfig(20, 10, 51, 10))).hasSize(1);
        assertThat(validator.validate(new SpeakingXpConfig(0, 0, 0, 0))).isEmpty();
    }

    @Test
    void dailyGoalNeedsBetweenTwoAndSixAscendingLevels() {
        assertThat(validator.validate(new DailyGoalConfig(List.of(20)))).isNotEmpty();
        assertThat(validator.validate(new DailyGoalConfig(List.of(5, 10, 20, 30, 50, 100, 200)))).isNotEmpty();
        assertThat(validator.validate(new DailyGoalConfig(List.of(5, 10, 20, 30, 50, 100)))).isEmpty();
    }

    @Test
    void dailyGoalRejectsDuplicatesUnorderedAndOutOfRangeLevels() {
        assertThat(validator.validate(new DailyGoalConfig(List.of(10, 10, 20)))).isNotEmpty();
        assertThat(validator.validate(new DailyGoalConfig(List.of(30, 20, 10)))).isNotEmpty();
        assertThat(validator.validate(new DailyGoalConfig(List.of(4, 20)))).isNotEmpty();
        assertThat(validator.validate(new DailyGoalConfig(List.of(20, 501)))).isNotEmpty();
    }
}
