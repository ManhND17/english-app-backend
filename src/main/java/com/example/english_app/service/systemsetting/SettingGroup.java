package com.example.english_app.service.systemsetting;

import com.example.english_app.service.systemsetting.config.DailyGoalConfig;
import com.example.english_app.service.systemsetting.config.LeagueConfig;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;
import com.example.english_app.service.systemsetting.config.PronunciationXpConfig;
import com.example.english_app.service.systemsetting.config.ReviewXpConfig;
import com.example.english_app.service.systemsetting.config.SettingValue;
import com.example.english_app.service.systemsetting.config.SpeakingXpConfig;

import java.util.Arrays;
import java.util.Optional;

public enum SettingGroup {
    MINIGAME_XP(MinigameXpConfig.class, MinigameXpConfig.DEFAULT),
    REVIEW_XP(ReviewXpConfig.class, ReviewXpConfig.DEFAULT),
    PRONUNCIATION_XP(PronunciationXpConfig.class, PronunciationXpConfig.DEFAULT),
    SPEAKING_XP(SpeakingXpConfig.class, SpeakingXpConfig.DEFAULT),
    DAILY_GOAL(DailyGoalConfig.class, DailyGoalConfig.DEFAULT),
    LEAGUE(LeagueConfig.class, LeagueConfig.DEFAULT);

    private final Class<? extends SettingValue> type;
    private final SettingValue defaultValue;

    SettingGroup(Class<? extends SettingValue> type, SettingValue defaultValue) {
        this.type = type;
        this.defaultValue = defaultValue;
    }

    public Class<? extends SettingValue> type() {
        return type;
    }

    public SettingValue defaultValue() {
        return defaultValue;
    }

    public static Optional<SettingGroup> parse(String name) {
        return Arrays.stream(values()).filter(group -> group.name().equals(name)).findFirst();
    }

    public static SettingGroup of(Class<? extends SettingValue> type) {
        return Arrays.stream(values()).filter(group -> group.type == type).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No setting group for " + type.getName()));
    }
}
