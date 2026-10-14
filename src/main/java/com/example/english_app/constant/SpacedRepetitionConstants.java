package com.example.english_app.constant;

/** SM-2 review schedule; quality is on the 0–5 SM-2 scale. */
public final class SpacedRepetitionConstants {

    private SpacedRepetitionConstants() {
    }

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
