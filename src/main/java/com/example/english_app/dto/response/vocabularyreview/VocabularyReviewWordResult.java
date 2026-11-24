package com.example.english_app.dto.response.vocabularyreview;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One word after its last exercise of the session: merged rating, new memory state, level change. */
public record VocabularyReviewWordResult(Long vocabularyId, String word, ReviewRating rating, Integer recallBeforePct,
                                         LearningStatus statusBefore, LearningStatus statusAfter,
                                         BigDecimal stabilityDays, LocalDateTime nextReviewAt, int bonusXp) {
}
