package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;

import java.util.Comparator;
import java.util.List;

import static com.example.english_app.util.TextUtils.normalize;

/** Grades one exercise and merges a word's exercises into one rating (adaptive v2 §2.5) and XP (§2.9). */
public final class VocabularyReviewGrading {

    /** Shorter words get no typo allowance: one letter off is a different word. */
    static final int MIN_LENGTH_FOR_TYPO = 4;

    private VocabularyReviewGrading() {
    }

    public record Graded(boolean correct, Integer editDistance) {
    }

    /** The learner's usual time on an exercise type, from their own past correct answers. */
    public record Timing(long answers, Double medianMs) {

        public static final Timing NONE = new Timing(0, null);
    }

    public static Graded grade(VocabularyExerciseType type, String answer, String expected) {
        if (answer == null || expected == null) {
            return new Graded(false, null);
        }
        if (type.choice()) {
            return new Graded(answer.trim().equalsIgnoreCase(expected), null);
        }
        int distance = levenshtein(normalize(answer), normalize(expected));
        return new Graded(distance == 0, distance);
    }

    /**
     * Wrong is Again, except a typed answer one letter off (Hard). Right with a hint is Hard. Then the learner's own
     * pace decides: much slower than usual is Hard, a typed answer much faster than usual is Easy, otherwise Good;
     * a choice can never prove Easy, and without enough past answers the pace is not used.
     */
    public static ReviewRating rate(VocabularyExerciseType type, Graded graded, int expectedLength, boolean hinted,
                                    Integer responseMs, Timing timing, AdaptiveReviewProperties properties) {
        if (!graded.correct()) {
            boolean typo = !type.choice() && graded.editDistance() != null && graded.editDistance() == 1
                    && expectedLength >= MIN_LENGTH_FOR_TYPO;
            return typo ? ReviewRating.HARD : ReviewRating.AGAIN;
        }
        if (hinted) {
            return ReviewRating.HARD;
        }
        if (responseMs == null || timing.medianMs() == null || timing.answers() < properties.getMinAnswersForTiming()) {
            return ReviewRating.GOOD;
        }
        if (responseMs > properties.getSlowFactor() * timing.medianMs()) {
            return ReviewRating.HARD;
        }
        if (!type.choice() && responseMs < properties.getFastFactor() * timing.medianMs()) {
            return ReviewRating.EASY;
        }
        return ReviewRating.GOOD;
    }

    /** One rating per word: any Again wins, then any Hard, else the rating of the strongest evidence. */
    public static ReviewRating merge(List<Rated> exercises) {
        if (exercises.stream().anyMatch(e -> e.rating() == ReviewRating.AGAIN)) return ReviewRating.AGAIN;
        if (exercises.stream().anyMatch(e -> e.rating() == ReviewRating.HARD)) return ReviewRating.HARD;
        return exercises.stream()
                .max(Comparator.comparingInt((Rated e) -> e.type().group().ordinal()))
                .map(Rated::rating)
                .orElse(ReviewRating.AGAIN);
    }

    public record Rated(VocabularyExerciseType type, ReviewRating rating) {
    }

    /** XP of a right answer by exercise group; half (rounded up) with a hint, nothing when wrong. */
    public static int xp(VocabularyExerciseGroup group, boolean correct, boolean hinted,
                         AdaptiveReviewProperties properties) {
        if (!correct) return 0;
        int xp = switch (group) {
            case RECOGNITION -> properties.getRecognitionXp();
            case RECALL -> properties.getRecallXp();
            case PRODUCTION -> properties.getProductionXp();
        };
        return hinted ? (xp + 1) / 2 : xp;
    }

    static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
