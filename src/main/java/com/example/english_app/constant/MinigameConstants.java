package com.example.english_app.constant;

import java.util.List;

/** Rules of word rounds and the SM-2 review schedule (docs/classroom/minigame_assignment/minigame_assignment_business.md). */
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

    // ── SM-2 review schedule (quality on the 0–5 scale) ──
    public static final int MAX_QUALITY = 5;
    public static final float INITIAL_EASINESS = 2.5f;
    public static final float MIN_EASINESS = 1.3f;
    /** Quality from which the word counts as remembered. */
    public static final int REMEMBERED_QUALITY = 3;
    /** Days until the review after the first and the second time the word is remembered. */
    public static final int FIRST_INTERVAL_DAYS = 1;
    public static final int SECOND_INTERVAL_DAYS = 6;
    /** Remembered this many times in a row, the last time with at least {@link #MASTERED_MIN_QUALITY}. */
    public static final int MASTERED_REPETITIONS = 3;
    public static final int MASTERED_MIN_QUALITY = 4;
}
