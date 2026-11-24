package com.example.english_app.service.adaptive.model;

import com.example.english_app.entity.enums.FsrsState;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * FSRS-5 memory model of one item (Ye et al.; open-source FSRS). Pure functions over a {@link Card}: recall
 * probability R(t) = (1 + F·t/S)^D with D = −0.5 and F = 19/81, so R equals 90% after S days.
 */
public final class Fsrs {

    static final double DECAY = -0.5;
    static final double FACTOR = 19.0 / 81.0;
    private static final double MIN_STABILITY = 0.001;

    private final double[] w;
    private final double desiredRetention;
    private final int maximumIntervalDays;

    public Fsrs(double[] weights, double desiredRetention, int maximumIntervalDays) {
        if (weights.length != 19) {
            throw new IllegalArgumentException("FSRS-5 needs 19 parameters");
        }
        this.w = weights.clone();
        this.desiredRetention = desiredRetention;
        this.maximumIntervalDays = maximumIntervalDays;
    }

    /** Memory state of an item; {@code lastReview} null means never reviewed. */
    public record Card(double stability, double difficulty, FsrsState state, LocalDateTime lastReview) {

        public static final Card NEW = new Card(0, 0, FsrsState.NEW, null);
    }

    /** Grades 1 Again, 2 Hard, 3 Good, 4 Easy. */
    public Card review(Card card, int grade, LocalDateTime now) {
        if (grade < 1 || grade > 4) {
            throw new IllegalArgumentException("grade must be 1-4");
        }
        if (card == null || card.lastReview() == null || card.state() == FsrsState.NEW) {
            return new Card(initialStability(grade), initialDifficulty(grade),
                    grade == 1 ? FsrsState.LEARNING : FsrsState.REVIEW, now);
        }
        double elapsedDays = elapsedDays(card.lastReview(), now);
        double difficulty = nextDifficulty(card.difficulty(), grade);
        double stability;
        if (elapsedDays < 1) {
            stability = shortTermStability(card.stability(), grade);
        } else {
            double recall = retrievability(elapsedDays, card.stability());
            stability = grade == 1
                    ? forgetStability(card.difficulty(), card.stability(), recall)
                    : recallStability(card.difficulty(), card.stability(), recall, grade);
        }
        FsrsState state = grade == 1 ? FsrsState.RELEARNING : FsrsState.REVIEW;
        return new Card(Math.max(MIN_STABILITY, stability), difficulty, state, now);
    }

    /** Probability of recalling the item now. */
    public double retrievability(Card card, LocalDateTime now) {
        if (card == null || card.lastReview() == null || card.stability() <= 0) {
            return 0;
        }
        return retrievability(elapsedDays(card.lastReview(), now), card.stability());
    }

    static double retrievability(double elapsedDays, double stability) {
        return Math.pow(1 + FACTOR * Math.max(0, elapsedDays) / stability, DECAY);
    }

    /** Days until recall falls to the desired retention, at least one day. */
    public int intervalDays(double stability) {
        double interval = stability / FACTOR * (Math.pow(desiredRetention, 1 / DECAY) - 1);
        return (int) Math.min(maximumIntervalDays, Math.max(1, Math.round(interval)));
    }

    double initialStability(int grade) {
        return Math.max(w[grade - 1], MIN_STABILITY);
    }

    double initialDifficulty(int grade) {
        return clampDifficulty(w[4] - Math.exp(w[5] * (grade - 1)) + 1);
    }

    double nextDifficulty(double difficulty, int grade) {
        double delta = -w[6] * (grade - 3);
        double damped = difficulty + delta * (10 - difficulty) / 9;
        return clampDifficulty(w[7] * initialDifficulty(4) + (1 - w[7]) * damped);
    }

    double recallStability(double difficulty, double stability, double recall, int grade) {
        double hardPenalty = grade == 2 ? w[15] : 1;
        double easyBonus = grade == 4 ? w[16] : 1;
        return stability * (1 + Math.exp(w[8]) * (11 - difficulty) * Math.pow(stability, -w[9])
                * (Math.exp((1 - recall) * w[10]) - 1) * hardPenalty * easyBonus);
    }

    double forgetStability(double difficulty, double stability, double recall) {
        double next = w[11] * Math.pow(difficulty, -w[12]) * (Math.pow(stability + 1, w[13]) - 1)
                * Math.exp((1 - recall) * w[14]);
        return Math.min(next, stability / Math.exp(w[17] * w[18]));
    }

    double shortTermStability(double stability, int grade) {
        return stability * Math.exp(w[17] * (grade - 3 + w[18]));
    }

    private static double clampDifficulty(double difficulty) {
        return Math.min(10, Math.max(1, difficulty));
    }

    private static double elapsedDays(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from, to).toMinutes() / 1440.0;
    }
}
