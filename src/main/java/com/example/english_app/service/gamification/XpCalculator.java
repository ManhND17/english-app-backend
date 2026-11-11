package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.service.systemsetting.config.MinigameXpConfig;

/** XP of a mini-game answer under the admin-configured amounts. */
public final class XpCalculator {

    private XpCalculator() {
    }

    /** Correct answers earn the game type's base XP plus the speed bonus; wrong answers earn nothing. */
    public static short answerXp(MinigameXpConfig config, GameType type, int durationSeconds, boolean correct) {
        if (!correct) {
            return 0;
        }
        int xp = config.baseXp(type);
        if (config.earnsSpeedBonus(durationSeconds)) {
            xp += config.speedBonusXp();
        }
        return (short) xp;
    }
}
