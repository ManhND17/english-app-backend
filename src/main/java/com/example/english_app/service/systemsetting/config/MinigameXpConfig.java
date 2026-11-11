package com.example.english_app.service.systemsetting.config;

import com.example.english_app.entity.enums.GameType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import static com.example.english_app.constant.MinigameConstants.FAST_ANSWER_SECONDS;
import static com.example.english_app.constant.MinigameConstants.MAX_COUNTED_QUESTION_SECONDS;
import static com.example.english_app.constant.MinigameConstants.SPEED_BONUS_XP;
import static com.example.english_app.constant.MinigameConstants.XP_FILL_CONTEXT;
import static com.example.english_app.constant.MinigameConstants.XP_LISTEN_CHOOSE;
import static com.example.english_app.constant.MinigameConstants.XP_MATCHING_FLASH;
import static com.example.english_app.constant.MinigameConstants.XP_WORD_SCRAMBLE;

/** XP per correct mini-game answer, plus the bonus for answering within {@code fastAnswerSeconds}. */
public record MinigameXpConfig(
        @NotNull(message = "XP Matching Flash không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer matchingFlash,
        @NotNull(message = "XP Listen & Choose không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer listenChoose,
        @NotNull(message = "XP Word Scramble không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer wordScramble,
        @NotNull(message = "XP Fill Context không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer fillContext,
        @NotNull(message = "XP thưởng trả lời nhanh không được để trống")
        @Min(value = 0, message = "XP thưởng phải từ 0 đến 100") @Max(value = 100, message = "XP thưởng phải từ 0 đến 100")
        Integer speedBonusXp,
        @NotNull(message = "Ngưỡng trả lời nhanh không được để trống")
        @Min(value = 1, message = "Ngưỡng trả lời nhanh phải từ 1 đến 30 giây")
        @Max(value = 30, message = "Ngưỡng trả lời nhanh phải từ 1 đến 30 giây")
        Integer fastAnswerSeconds
) implements SettingValue {

    public static final MinigameXpConfig DEFAULT = new MinigameXpConfig(
            XP_MATCHING_FLASH, XP_LISTEN_CHOOSE, XP_WORD_SCRAMBLE, XP_FILL_CONTEXT, SPEED_BONUS_XP, FAST_ANSWER_SECONDS);

    public int baseXp(GameType type) {
        return switch (type) {
            case MATCHING_FLASH -> matchingFlash;
            case LISTEN_CHOOSE -> listenChoose;
            case WORD_SCRAMBLE -> wordScramble;
            case FILL_CONTEXT -> fillContext;
        };
    }

    /** False when the bonus is 0, so a "speed bonus" is never reported for an answer that earned nothing extra. */
    public boolean earnsSpeedBonus(int answerSeconds) {
        return speedBonusXp > 0 && answerSeconds <= fastAnswerSeconds;
    }

    // A threshold at or above the per-question study-time cap would make every counted answer "fast".
    @JsonIgnore
    @AssertTrue(message = "Ngưỡng trả lời nhanh phải nhỏ hơn thời gian tối đa tính cho một câu")
    public boolean isFastThresholdBelowQuestionCap() {
        return fastAnswerSeconds == null || fastAnswerSeconds < MAX_COUNTED_QUESTION_SECONDS;
    }
}
