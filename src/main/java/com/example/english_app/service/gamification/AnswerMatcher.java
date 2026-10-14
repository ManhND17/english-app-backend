package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.GameType;
import com.example.english_app.util.TextUtils;

/** Grades an answer against the expected one stored with the question. */
public final class AnswerMatcher {

    private AnswerMatcher() {
    }

    /** Choice games compare option keys; typed games compare words, ignoring case, extra spaces and curly quotes. */
    public static boolean matches(GameType gameType, String answer, String expected) {
        if (answer == null || expected == null) {
            return false;
        }
        return switch (gameType) {
            case MATCHING_FLASH, LISTEN_CHOOSE -> answer.trim().equalsIgnoreCase(expected);
            case WORD_SCRAMBLE, FILL_CONTEXT -> TextUtils.normalize(answer).equals(TextUtils.normalize(expected));
        };
    }
}
