package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

import static com.example.english_app.constant.SpacedRepetitionConstants.*;

/**
 * SM-2 review schedule of a word, shared by Flashcard reviews and mini-game rounds. Quality is on the 0–5 SM-2 scale:
 * 3 or more means the word was remembered.
 */
@Component
public class SpacedRepetition {

    public static int quality(ReviewRating rating) {
        return switch (rating) {
            case AGAIN -> 0;
            case HARD -> 1;
            case FAIR -> 3;
            case GOOD -> 4;
            case EASY -> 5;
        };
    }

    /** Quality of a finished mini-game round from its correct answers out of four. */
    public static int qualityFromCorrectCount(int correctCount) {
        return switch (correctCount) {
            case 4 -> 5;
            case 3 -> 4;
            case 2 -> 3;
            case 1 -> 1;
            default -> 0;
        };
    }

    /**
     * Schedules the next review: a remembered word waits 1 day, then 6, then the last interval times the easiness;
     * a forgotten one starts again at 1 day. The status follows the same result.
     */
    public void apply(StudentVocabularyProgress progress, int quality, LocalDateTime now) {
        float easiness = progress.getEasinessFactor() != null ? progress.getEasinessFactor() : INITIAL_EASINESS;
        int repetitions = progress.getRepetitions() != null ? progress.getRepetitions() : 0;
        int interval = progress.getIntervalDays() != null ? progress.getIntervalDays() : 0;

        if (quality >= REMEMBERED_QUALITY) {
            interval = switch (repetitions) {
                case 0 -> FIRST_INTERVAL_DAYS;
                case 1 -> SECOND_INTERVAL_DAYS;
                default -> Math.round(interval * easiness);
            };
            repetitions++;
        } else {
            repetitions = 0;
            interval = FIRST_INTERVAL_DAYS;
        }
        easiness += (float) (0.1 - (MAX_QUALITY - quality) * (0.08 + (MAX_QUALITY - quality) * 0.02));
        easiness = Math.max(MIN_EASINESS, easiness);

        progress.setEasinessFactor(easiness);
        progress.setRepetitions(repetitions);
        progress.setIntervalDays(interval);
        progress.setNextReviewAt(now.plusDays(interval));
        progress.setLastPracticedAt(now);
        progress.setStatus(status(quality, repetitions));
    }

    private static LearningStatus status(int quality, int repetitions) {
        if (quality < REMEMBERED_QUALITY) {
            return LearningStatus.LEARNING;
        }
        return repetitions >= MASTERED_REPETITIONS && quality >= MASTERED_MIN_QUALITY
                ? LearningStatus.MASTERED
                : LearningStatus.REVIEWING;
    }
}
