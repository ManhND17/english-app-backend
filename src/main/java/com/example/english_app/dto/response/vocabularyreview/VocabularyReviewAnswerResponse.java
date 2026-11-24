package com.example.english_app.dto.response.vocabularyreview;

import com.example.english_app.entity.enums.ReviewRating;

import java.util.List;

/**
 * Result of one exercise. {@code wordResults} lists the words whose last exercise this was; {@code nextPosition}
 * is null after the last exercise, then the app completes the session.
 */
public record VocabularyReviewAnswerResponse(int position, boolean correct, String expectedAnswer,
                                             List<VocabularyReviewSessionResponse.PairResult> pairs,
                                             ReviewRating rating, int xpEarned, int sessionXp, Integer nextPosition,
                                             List<VocabularyReviewWordResult> wordResults, Integer totalXp,
                                             Short currentStreak) {
}
