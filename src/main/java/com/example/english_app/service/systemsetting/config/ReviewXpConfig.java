package com.example.english_app.service.systemsetting.config;

import com.example.english_app.entity.enums.ReviewRating;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** XP of a vocabulary review by the rating the learner gave the word. */
public record ReviewXpConfig(
        @NotNull(message = "XP mức AGAIN không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 50") @Max(value = 50, message = "XP phải từ 0 đến 50")
        Integer again,
        @NotNull(message = "XP mức HARD không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 50") @Max(value = 50, message = "XP phải từ 0 đến 50")
        Integer hard,
        @NotNull(message = "XP mức FAIR không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 50") @Max(value = 50, message = "XP phải từ 0 đến 50")
        Integer fair,
        @NotNull(message = "XP mức GOOD không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 50") @Max(value = 50, message = "XP phải từ 0 đến 50")
        Integer good,
        @NotNull(message = "XP mức EASY không được để trống")
        @Min(value = 0, message = "XP phải từ 0 đến 50") @Max(value = 50, message = "XP phải từ 0 đến 50")
        Integer easy
) implements SettingValue {

    public static final ReviewXpConfig DEFAULT = new ReviewXpConfig(0, 2, 4, 5, 8);

    public int xpFor(ReviewRating rating) {
        return switch (rating) {
            case AGAIN -> again;
            case HARD -> hard;
            case FAIR -> fair;
            case GOOD -> good;
            case EASY -> easy;
        };
    }

    @JsonIgnore
    @AssertTrue(message = "XP phải không giảm khi mức đánh giá tăng (AGAIN ≤ HARD ≤ FAIR ≤ GOOD ≤ EASY)")
    public boolean isNonDecreasing() {
        if (again == null || hard == null || fair == null || good == null || easy == null) {
            return true;
        }
        return again <= hard && hard <= fair && fair <= good && good <= easy;
    }
}
