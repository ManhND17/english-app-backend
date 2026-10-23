package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;


import static com.example.english_app.constant.MinigameConstants.*;

/** XP of a mini-game answer and the daily streak that answers keep alive. */
public final class XpCalculator {

    private XpCalculator() {
    }

    /** Correct answers earn the game type's base XP plus the speed bonus; wrong answers earn nothing. */
    public static short answerXp(GameType type, int durationSeconds, boolean correct) {
        if (!correct) {
            return 0;
        }
        int xp = switch (type) {
            case MATCHING_FLASH -> XP_MATCHING_FLASH;
            case LISTEN_CHOOSE -> XP_LISTEN_CHOOSE;
            case WORD_SCRAMBLE -> XP_WORD_SCRAMBLE;
            case FILL_CONTEXT -> XP_FILL_CONTEXT;
        };
        if (durationSeconds <= FAST_ANSWER_SECONDS) {
            xp += SPEED_BONUS_XP;
        }
        return (short) xp;
    }
}
