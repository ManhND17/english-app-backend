package com.example.english_app.service.gamification;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SpacedRepetitionTest {

    private static final LocalDateTime DAY_1 = LocalDateTime.of(2026, 10, 1, 9, 0);

    private final SpacedRepetition spacedRepetition = new SpacedRepetition();

    @Test
    void roundQualityFollowsCorrectAnswersOutOfFour() {
        assertThat(SpacedRepetition.qualityFromCorrectCount(4)).isEqualTo(5);
        assertThat(SpacedRepetition.qualityFromCorrectCount(3)).isEqualTo(4);
        assertThat(SpacedRepetition.qualityFromCorrectCount(2)).isEqualTo(3);
        assertThat(SpacedRepetition.qualityFromCorrectCount(1)).isEqualTo(1);
        assertThat(SpacedRepetition.qualityFromCorrectCount(0)).isEqualTo(0);
    }

    @Test
    void flashcardRatingsKeepTheirQuality() {
        assertThat(SpacedRepetition.quality(ReviewRating.AGAIN)).isEqualTo(0);
        assertThat(SpacedRepetition.quality(ReviewRating.HARD)).isEqualTo(1);
        assertThat(SpacedRepetition.quality(ReviewRating.FAIR)).isEqualTo(3);
        assertThat(SpacedRepetition.quality(ReviewRating.GOOD)).isEqualTo(4);
        assertThat(SpacedRepetition.quality(ReviewRating.EASY)).isEqualTo(5);
    }

    /** The "luggage" example of minigame_assignment_business.md, section 2.5. */
    @Test
    void luggageExampleFromTheBusinessDocument() {
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder().build();

        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(3), DAY_1);
        assertSchedule(progress, 1, 2.5f, LearningStatus.REVIEWING);

        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(4), DAY_1.plusDays(1));
        assertSchedule(progress, 6, 2.6f, LearningStatus.REVIEWING);

        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(4), DAY_1.plusDays(7));
        assertSchedule(progress, 16, 2.7f, LearningStatus.MASTERED);

        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(1), DAY_1.plusDays(23));
        assertSchedule(progress, 1, 2.16f, LearningStatus.LEARNING);
        assertThat(progress.getRepetitions()).isZero();
    }

    @Test
    void anyForgottenResultSendsTheWordBackToLearning() {
        StudentVocabularyProgress mastered = StudentVocabularyProgress.builder()
                .status(LearningStatus.MASTERED).repetitions(4).intervalDays(30).easinessFactor(2.8f).build();

        spacedRepetition.apply(mastered, SpacedRepetition.quality(ReviewRating.HARD), DAY_1);

        assertThat(mastered.getStatus()).isEqualTo(LearningStatus.LEARNING);
        assertThat(mastered.getIntervalDays()).isEqualTo(1);
    }

    @Test
    void newWordForgottenOnItsFirstRoundIsLearningNotNew() {
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder().build();

        spacedRepetition.apply(progress, SpacedRepetition.qualityFromCorrectCount(1), DAY_1);

        assertThat(progress.getStatus()).isEqualTo(LearningStatus.LEARNING);
    }

    @Test
    void easinessNeverDropsBelowTheFloor() {
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder().easinessFactor(1.35f).build();

        spacedRepetition.apply(progress, 0, DAY_1);

        assertThat(progress.getEasinessFactor()).isEqualTo(1.3f);
    }

    @Test
    void nextReviewIsTheIntervalAfterThePractice() {
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder().build();

        spacedRepetition.apply(progress, 5, DAY_1);

        assertThat(progress.getLastPracticedAt()).isEqualTo(DAY_1);
        assertThat(progress.getNextReviewAt()).isEqualTo(DAY_1.plusDays(1));
    }

    private static void assertSchedule(StudentVocabularyProgress progress, int intervalDays, float easiness,
            LearningStatus status) {
        assertThat(progress.getIntervalDays()).isEqualTo(intervalDays);
        assertThat(progress.getEasinessFactor()).isCloseTo(easiness, within(0.001f));
        assertThat(progress.getStatus()).isEqualTo(status);
    }
}
