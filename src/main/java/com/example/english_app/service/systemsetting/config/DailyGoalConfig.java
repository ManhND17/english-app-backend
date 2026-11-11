package com.example.english_app.service.systemsetting.config;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The daily XP goals a learner can pick during onboarding. */
public record DailyGoalConfig(
        @NotNull(message = "Danh sách mục tiêu XP không được để trống")
        @Size(min = 2, max = 6, message = "Cần từ 2 đến 6 mức mục tiêu XP")
        List<Integer> options
) implements SettingValue {

    private static final int MIN_GOAL = 5;
    private static final int MAX_GOAL = 500;

    public static final DailyGoalConfig DEFAULT = new DailyGoalConfig(List.of(10, 20, 30, 50));

    @JsonIgnore
    @AssertTrue(message = "Mỗi mức mục tiêu XP phải từ 5 đến 500 và các mức phải tăng dần, không trùng nhau")
    public boolean isOptionsAscendingWithinRange() {
        if (options == null) {
            return true;
        }
        Integer previous = null;
        for (Integer goal : options) {
            if (goal == null || goal < MIN_GOAL || goal > MAX_GOAL || (previous != null && goal <= previous)) {
                return false;
            }
            previous = goal;
        }
        return true;
    }
}
