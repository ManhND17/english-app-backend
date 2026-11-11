package com.example.english_app.service.systemsetting.config;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** XP of a pronunciation attempt by overall score tier; a word's XP only grows within a day and is capped per day. */
public record PronunciationXpConfig(
        @NotNull(message = "Điểm tối thiểu để nhận XP không được để trống")
        @Min(value = 0, message = "Điểm phải từ 0 đến 100") @Max(value = 100, message = "Điểm phải từ 0 đến 100")
        Integer minScoreForXp,
        @NotNull(message = "Ngưỡng điểm mức trung bình không được để trống")
        @Min(value = 0, message = "Điểm phải từ 0 đến 100") @Max(value = 100, message = "Điểm phải từ 0 đến 100")
        Integer mediumScore,
        @NotNull(message = "Ngưỡng điểm mức cao không được để trống")
        @Min(value = 0, message = "Điểm phải từ 0 đến 100") @Max(value = 100, message = "Điểm phải từ 0 đến 100")
        Integer highScore,
        @NotNull(message = "XP mức thấp không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer xpLow,
        @NotNull(message = "XP mức trung bình không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer xpMedium,
        @NotNull(message = "XP mức cao không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 100") @Max(value = 100, message = "XP phải từ 0 đến 100")
        Integer xpHigh,
        @NotNull(message = "Trần XP mỗi ngày không được để trống")
        @Min(value = 1, message = "Trần XP mỗi ngày phải từ 1 đến 1000") @Max(value = 1000, message = "Trần XP mỗi ngày phải từ 1 đến 1000")
        Integer dailyXpCap
) implements SettingValue {

    public static final PronunciationXpConfig DEFAULT = new PronunciationXpConfig(40, 60, 80, 10, 15, 20, 100);

    /** XP of one word at this overall score: nothing below {@code minScoreForXp}, then the tier the score reaches. */
    public int tierXp(Short overallScore) {
        if (overallScore == null || overallScore < minScoreForXp) {
            return 0;
        }
        if (overallScore >= highScore) {
            return xpHigh;
        }
        if (overallScore >= mediumScore) {
            return xpMedium;
        }
        return xpLow;
    }

    @JsonIgnore
    @AssertTrue(message = "Các ngưỡng điểm phải tăng dần: tối thiểu < trung bình < cao")
    public boolean isScoreThresholdsAscending() {
        if (minScoreForXp == null || mediumScore == null || highScore == null) {
            return true;
        }
        return minScoreForXp < mediumScore && mediumScore < highScore;
    }

    @JsonIgnore
    @AssertTrue(message = "XP phải không giảm theo mức điểm (thấp ≤ trung bình ≤ cao)")
    public boolean isXpNonDecreasing() {
        if (xpLow == null || xpMedium == null || xpHigh == null) {
            return true;
        }
        return xpLow <= xpMedium && xpMedium <= xpHigh;
    }

    @JsonIgnore
    @AssertTrue(message = "Trần XP mỗi ngày phải lớn hơn hoặc bằng XP mức cao")
    public boolean isDailyCapCoversTopTier() {
        return dailyXpCap == null || xpHigh == null || dailyXpCap >= xpHigh;
    }
}
