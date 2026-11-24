package com.example.english_app.service.adaptive.model;

import com.example.english_app.config.AdaptiveFsrsProperties;
import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.FsrsState;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MemoryModelsTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 1, 9, 0);
    private final AdaptiveFsrsProperties fsrsProperties = new AdaptiveFsrsProperties();
    private final Fsrs fsrs = new Fsrs(fsrsProperties.getWeights(), 0.9, 3650);

    @Test
    void recallIsNinetyPercentAfterStabilityDaysAndTheIntervalEqualsStability() {
        assertThat(Fsrs.retrievability(10, 10)).isCloseTo(0.9, within(1e-9));
        assertThat(Fsrs.retrievability(0, 10)).isEqualTo(1.0);
        assertThat(fsrs.intervalDays(10)).isEqualTo(10);
        assertThat(fsrs.intervalDays(0.2)).isEqualTo(1);
    }

    @Test
    void aFirstReviewStartsFromTheGradeAndBetterGradesLastLonger() {
        Fsrs.Card again = fsrs.review(Fsrs.Card.NEW, 1, T0);
        Fsrs.Card good = fsrs.review(Fsrs.Card.NEW, 3, T0);
        Fsrs.Card easy = fsrs.review(Fsrs.Card.NEW, 4, T0);
        assertThat(again.state()).isEqualTo(FsrsState.LEARNING);
        assertThat(good.state()).isEqualTo(FsrsState.REVIEW);
        assertThat(again.stability()).isLessThan(good.stability());
        assertThat(good.stability()).isLessThan(easy.stability());
        assertThat(easy.difficulty()).isLessThan(again.difficulty());
    }

    @Test
    void rememberingOnTimeRaisesStabilityAndForgettingCutsIt() {
        Fsrs.Card card = new Fsrs.Card(10, 5, FsrsState.REVIEW, T0);
        LocalDateTime due = T0.plusDays(10);
        Fsrs.Card good = fsrs.review(card, 3, due);
        Fsrs.Card hard = fsrs.review(card, 2, due);
        Fsrs.Card again = fsrs.review(card, 1, due);
        assertThat(good.stability()).isGreaterThan(10);
        assertThat(hard.stability()).isLessThan(good.stability());
        assertThat(again.stability()).isLessThan(10);
        assertThat(again.state()).isEqualTo(FsrsState.RELEARNING);
        assertThat(again.difficulty()).isGreaterThan(good.difficulty());
        assertThat(good.difficulty()).isBetween(1.0, 10.0);
    }

    @Test
    void eloMovesMoreForASurpriseAndLessAsAnswersAccumulate() {
        assertThat(Elo.expected(1100, 1100)).isCloseTo(0.5, within(1e-9));
        Elo.Result rightOnHard = Elo.update(1100, 0, 1250, 0, true, 174, 0.05, 87, 0.05);
        Elo.Result rightOnEasy = Elo.update(1100, 0, 950, 0, true, 174, 0.05, 87, 0.05);
        Elo.Result wrongOnEasy = Elo.update(1100, 0, 950, 0, false, 174, 0.05, 87, 0.05);
        assertThat(rightOnHard.ability() - 1100).isGreaterThan(rightOnEasy.ability() - 1100);
        assertThat(wrongOnEasy.ability()).isLessThan(1100);
        assertThat(rightOnHard.difficulty()).isLessThan(1250);
        assertThat(Elo.k(174, 0.05, 40)).isCloseTo(58, within(1e-9));
    }

    @Test
    void kalmanTrustsTheFirstScoresMoreAndForgetsCertaintyOverTime() {
        Kalman.Estimate prior = new Kalman.Estimate(50, 400);
        Kalman.Estimate afterOne = Kalman.update(prior, 80, 100);
        assertThat(afterOne.mean()).isCloseTo(74, within(1e-9));
        assertThat(afterOne.variance()).isCloseTo(80, within(1e-9));
        Kalman.Estimate afterTwo = Kalman.update(afterOne, 50, 100);
        assertThat(afterTwo.mean() - afterOne.mean()).isGreaterThan(-24 * 0.5);
        assertThat(Kalman.predict(afterTwo, 1.0, 30).variance()).isCloseTo(afterTwo.variance() + 30, within(1e-9));
    }

    @Test
    void aWordIsMasteredOnlyWithStabilityAndTwoSpacedTypedAnswers() {
        WordMemory memory = new WordMemory(fsrsProperties, new AdaptiveReviewProperties());
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder()
                .status(LearningStatus.REVIEWING)
                .fsrsStability(java.math.BigDecimal.valueOf(30))
                .fsrsDifficulty(java.math.BigDecimal.valueOf(5))
                .fsrsState(FsrsState.REVIEW)
                .lastReviewAt(T0)
                .build();

        memory.review(progress, ReviewRating.GOOD, WordMemory.Evidence.NONE, T0.plusDays(30));
        assertThat(progress.getStatus()).isEqualTo(LearningStatus.REVIEWING);

        memory.review(progress, ReviewRating.GOOD, new WordMemory.Evidence(true, false), T0.plusDays(31));
        memory.review(progress, ReviewRating.GOOD, new WordMemory.Evidence(true, false), T0.plusDays(33));
        assertThat(progress.getTypedCorrectCount()).isEqualTo((short) 1);

        memory.review(progress, ReviewRating.GOOD, new WordMemory.Evidence(true, false), T0.plusDays(40));
        assertThat(progress.getTypedCorrectCount()).isEqualTo((short) 2);
        assertThat(progress.getStatus()).isEqualTo(LearningStatus.MASTERED);

        memory.review(progress, ReviewRating.AGAIN, WordMemory.Evidence.NONE, T0.plusDays(90));
        assertThat(progress.getStatus()).isIn(LearningStatus.LEARNING, LearningStatus.REVIEWING);
        assertThat(progress.getStatusChangedAt()).isEqualTo(T0.plusDays(90));
    }

    @Test
    void ratingsMapToFsrsGrades() {
        assertThat(WordMemory.grade(ReviewRating.AGAIN)).isEqualTo(1);
        assertThat(WordMemory.grade(ReviewRating.HARD)).isEqualTo(2);
        assertThat(WordMemory.grade(ReviewRating.FAIR)).isEqualTo(3);
        assertThat(WordMemory.grade(ReviewRating.GOOD)).isEqualTo(3);
        assertThat(WordMemory.grade(ReviewRating.EASY)).isEqualTo(4);
    }
}
