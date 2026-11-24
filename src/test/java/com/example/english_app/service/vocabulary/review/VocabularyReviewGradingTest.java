package com.example.english_app.service.vocabulary.review;

import com.example.english_app.config.AdaptiveReviewProperties;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Graded;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Rated;
import com.example.english_app.service.vocabulary.review.VocabularyReviewGrading.Timing;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static com.example.english_app.entity.enums.VocabularyExerciseType.*;
import static org.assertj.core.api.Assertions.assertThat;

class VocabularyReviewGradingTest {

    private final AdaptiveReviewProperties properties = new AdaptiveReviewProperties();
    private final Timing usual = new Timing(20, 4000.0);

    @Test
    void typedAnswersIgnoreCaseAndSpacesAndChoicesCompareKeys() {
        assertThat(VocabularyReviewGrading.grade(TYPE_FROM_MEANING, "  Decision ", "decision").correct()).isTrue();
        assertThat(VocabularyReviewGrading.grade(TYPE_FROM_MEANING, "decisoin", "decision").editDistance()).isEqualTo(2);
        assertThat(VocabularyReviewGrading.grade(CLOZE_PICK, "b", "B").correct()).isTrue();
        assertThat(VocabularyReviewGrading.grade(CLOZE_PICK, null, "B").correct()).isFalse();
    }

    @Test
    void wrongIsAgainButOneLetterOffInALongWordIsHard() {
        Graded typo = VocabularyReviewGrading.grade(DICTATION, "decisio", "decision");
        assertThat(rate(DICTATION, typo, 8, false, null, Timing.NONE)).isEqualTo(ReviewRating.HARD);
        Graded shortTypo = VocabularyReviewGrading.grade(DICTATION, "cap", "cat");
        assertThat(rate(DICTATION, shortTypo, 3, false, null, Timing.NONE)).isEqualTo(ReviewRating.AGAIN);
        assertThat(rate(CLOZE_PICK, new Graded(false, null), 1, false, null, Timing.NONE)).isEqualTo(ReviewRating.AGAIN);
    }

    @Test
    void aHintOrASlowAnswerIsHardAndOnlyAFastTypedAnswerIsEasy() {
        Graded right = new Graded(true, 0);
        assertThat(rate(TYPE_FROM_MEANING, right, 8, true, 1000, usual)).isEqualTo(ReviewRating.HARD);
        assertThat(rate(TYPE_FROM_MEANING, right, 8, false, 9000, usual)).isEqualTo(ReviewRating.HARD);
        assertThat(rate(TYPE_FROM_MEANING, right, 8, false, 2000, usual)).isEqualTo(ReviewRating.EASY);
        assertThat(rate(CLOZE_PICK, right, 1, false, 2000, usual)).isEqualTo(ReviewRating.GOOD);
        assertThat(rate(TYPE_FROM_MEANING, right, 8, false, 2000, new Timing(9, 4000.0))).isEqualTo(ReviewRating.GOOD);
        assertThat(rate(TYPE_FROM_MEANING, right, 8, false, null, usual)).isEqualTo(ReviewRating.GOOD);
    }

    @Test
    void aWordTakesItsWorstRatingOrTheRatingOfItsStrongestEvidence() {
        assertThat(VocabularyReviewGrading.merge(List.of(new Rated(LISTEN_PICK_WORD, ReviewRating.GOOD),
                new Rated(TYPE_FROM_MEANING, ReviewRating.AGAIN)))).isEqualTo(ReviewRating.AGAIN);
        assertThat(VocabularyReviewGrading.merge(List.of(new Rated(SCRAMBLE, ReviewRating.HARD),
                new Rated(DICTATION, ReviewRating.EASY)))).isEqualTo(ReviewRating.HARD);
        assertThat(VocabularyReviewGrading.merge(List.of(new Rated(LISTEN_PICK_WORD, ReviewRating.GOOD),
                new Rated(DICTATION, ReviewRating.EASY)))).isEqualTo(ReviewRating.EASY);
    }

    @Test
    void xpFollowsTheGroupAndAHintHalvesIt() {
        assertThat(VocabularyReviewGrading.xp(VocabularyExerciseGroup.PRODUCTION, true, false, properties)).isEqualTo(4);
        assertThat(VocabularyReviewGrading.xp(VocabularyExerciseGroup.PRODUCTION, true, true, properties)).isEqualTo(2);
        assertThat(VocabularyReviewGrading.xp(VocabularyExerciseGroup.RECOGNITION, true, true, properties)).isEqualTo(1);
        assertThat(VocabularyReviewGrading.xp(VocabularyExerciseGroup.RECALL, false, false, properties)).isZero();
    }

    @Test
    void impossibleAnswerTimesAreIgnored() {
        LocalDateTime issued = LocalDateTime.of(2026, 11, 24, 9, 0);
        LocalDateTime now = issued.plusSeconds(10);
        assertThat(VocabularyReviewService.trustedResponseMs(4000, issued, now)).isEqualTo(4000);
        assertThat(VocabularyReviewService.trustedResponseMs(100, issued, now)).isNull();
        assertThat(VocabularyReviewService.trustedResponseMs(60000, issued, now)).isNull();
        assertThat(VocabularyReviewService.trustedResponseMs(null, issued, now)).isNull();
    }

    private ReviewRating rate(VocabularyExerciseType type, Graded graded, int length, boolean hinted, Integer ms,
                              Timing timing) {
        return VocabularyReviewGrading.rate(type, graded, length, hinted, ms, timing, properties);
    }
}
