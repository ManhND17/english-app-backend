package com.example.english_app.constant;

import java.util.List;

/** Rules of word rounds (docs/course/minigame_assignment/minigame_assignment_business.md); the review schedule is in WordMemory. */
public final class MinigameConstants {

    private MinigameConstants() {
    }

    // ── Round ──
    public static final int QUESTIONS_PER_ROUND = 4;
    public static final int MAX_SCORE = 100;

    // ── Answer choices ──
    public static final List<String> OPTION_KEYS = List.of("A", "B", "C", "D");
    public static final int WRONG_CHOICES = OPTION_KEYS.size() - 1;
    /** Candidate words fetched per query when picking wrong choices. */
    public static final int DISTRACTOR_POOL = 20;

    // ── Question content ──
    /** Replaces the word in a Fill Context sentence. */
    public static final String BLANK = "____";
    /** Reshuffles allowed so Word Scramble letters differ from the word. */
    public static final int SHUFFLE_ATTEMPTS = 10;

    // ── Data a word needs to be playable (VocabularyResponse.missingForGames) ──
    public static final String MISSING_DEFINITION = "DEFINITION_VI";
    public static final String MISSING_AUDIO = "AUDIO";
    public static final String MISSING_EXAMPLE_SENTENCE = "EXAMPLE_SENTENCE";

    // ── XP per correct answer: defaults only; admins override them through MinigameXpConfig ──
    public static final int XP_MATCHING_FLASH = 10;
    public static final int XP_LISTEN_CHOOSE = 10;
    public static final int XP_WORD_SCRAMBLE = 15;
    public static final int XP_FILL_CONTEXT = 20;
    /** Answers within this many seconds earn {@link #SPEED_BONUS_XP}. */
    public static final int FAST_ANSWER_SECONDS = 3;
    public static final int SPEED_BONUS_XP = 5;
    /** Taken off the measured answer time to make up for network delay. */
    public static final int NETWORK_ALLOWANCE_SECONDS = 1;
    /**
     * Study time counted for one question at most: a question left open (app closed, round resumed hours later)
     * must not add hours to the round's study time.
     */
    public static final int MAX_COUNTED_QUESTION_SECONDS = 120;

    // ── Topic history ──
    public static final int HISTORY_RECENT_ROUNDS = 10;
    public static final int HISTORY_WRONG_WORDS = 5;
}
