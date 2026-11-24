package com.example.english_app.service.adaptive.model;

import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * A learner's memory of each word, shared by review sessions, flashcards and mini-games (adaptive v2 §2.7, §3.1):
 * FSRS schedules the next review, and the word's level follows its stability plus the typed evidence behind it.
 */
@Component
public class WordMemory {

    private final Fsrs fsrs;
    private final AdaptiveReviewProperties review;

    public WordMemory(AdaptiveFsrsProperties fsrsProperties, AdaptiveReviewProperties review) {
        this.fsrs = new Fsrs(fsrsProperties.getWeights(), fsrsProperties.getDesiredRetention(),
                fsrsProperties.getMaximumIntervalDays());
        this.review = review;
    }

    /**
     * What a review proved beyond the rating: a typed answer without hint, an answer about the word's usage.
     * Self-rated flashcards prove neither.
     */
    public record Evidence(boolean typedCorrect, boolean usageCorrect) {

        public static final Evidence NONE = new Evidence(false, false);
    }

    /** Probability of recalling the word now; 0 for a word never reviewed. */
    public double recall(StudentVocabularyProgress progress, LocalDateTime now) {
        return fsrs.retrievability(card(progress), now);
    }

    public void review(StudentVocabularyProgress progress, ReviewRating rating, Evidence evidence,
                       LocalDateTime now) {
        Fsrs.Card next = fsrs.review(card(progress), grade(rating), now);
        progress.setFsrsStability(decimal(next.stability(), 2));
        progress.setFsrsDifficulty(decimal(next.difficulty(), 2));
        progress.setFsrsState(next.state());
        progress.setLastReviewAt(now);
        progress.setLastPracticedAt(now);
        progress.setNextReviewAt(now.plusDays(fsrs.intervalDays(next.stability())));
        countEvidence(progress, evidence, now);

        LearningStatus level = level(next.stability(), progress.getTypedCorrectCount(),
                progress.getUsageCorrectCount());
        if (level != progress.getStatus()) {
            progress.setStatus(level);
            progress.setStatusChangedAt(now);
        }
    }

    /** Days until the word is due again, from its current stability. */
    public int intervalDays(StudentVocabularyProgress progress) {
        return progress.getFsrsStability() == null ? 0 : fsrs.intervalDays(progress.getFsrsStability().doubleValue());
    }

    public static int grade(ReviewRating rating) {
        return switch (rating) {
            case AGAIN -> 1;
            case HARD -> 2;
            case FAIR, GOOD -> 3;
            case EASY -> 4;
        };
    }

    LearningStatus level(double stability, int typedCorrect, int usageCorrect) {
        if (stability < review.getLearningStabilityDays()) {
            return LearningStatus.LEARNING;
        }
        if (stability < review.getMasteredStabilityDays() || typedCorrect < review.getRequiredTypedCorrect()) {
            return LearningStatus.REVIEWING;
        }
        return stability >= review.getProficientStabilityDays() && usageCorrect >= review.getRequiredUsageCorrect()
                ? LearningStatus.PROFICIENT
                : LearningStatus.MASTERED;
    }

    /** Typed answers count only when far enough apart; usage answers at most once a day. */
    private void countEvidence(StudentVocabularyProgress progress, Evidence evidence, LocalDateTime now) {
        LocalDateTime lastTyped = progress.getLastTypedCorrectAt();
        if (evidence.typedCorrect()
                && (lastTyped == null || Duration.between(lastTyped, now).toDays() >= review.getMasteredSpacingDays())) {
            progress.setTypedCorrectCount((short) (progress.getTypedCorrectCount() + 1));
            progress.setLastTypedCorrectAt(now);
        }
        LocalDateTime lastUsage = progress.getLastUsageCorrectAt();
        if (evidence.usageCorrect() && (lastUsage == null || !lastUsage.toLocalDate().equals(now.toLocalDate()))) {
            progress.setUsageCorrectCount((short) (progress.getUsageCorrectCount() + 1));
            progress.setLastUsageCorrectAt(now);
        }
    }

    private static Fsrs.Card card(StudentVocabularyProgress progress) {
        if (progress.getFsrsStability() == null || progress.getLastReviewAt() == null) {
            return Fsrs.Card.NEW;
        }
        return new Fsrs.Card(progress.getFsrsStability().doubleValue(),
                progress.getFsrsDifficulty() == null ? 5 : progress.getFsrsDifficulty().doubleValue(),
                progress.getFsrsState(), progress.getLastReviewAt());
    }

    private static BigDecimal decimal(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP);
    }
}
