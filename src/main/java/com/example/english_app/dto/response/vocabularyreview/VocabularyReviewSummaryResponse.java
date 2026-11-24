package com.example.english_app.dto.response.vocabularyreview;

import com.example.english_app.entity.enums.VocabularyReviewStatus;

import java.util.List;

/**
 * End of a session. {@code rememberedWords}: rated Hard or better; {@code forgottenWords}: Again;
 * {@code unfinishedWords}: left before their last exercise, still due.
 */
public record VocabularyReviewSummaryResponse(Long sessionId, VocabularyReviewStatus status, int wordCount,
                                              int exerciseCount, int answeredCount, int correctCount, int xpEarned,
                                              int rememberedWords, int forgottenWords, int unfinishedWords,
                                              int levelUps, int levelDowns, List<VocabularyReviewWordResult> words) {
}
