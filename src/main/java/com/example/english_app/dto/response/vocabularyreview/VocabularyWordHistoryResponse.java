package com.example.english_app.dto.response.vocabularyreview;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** The evidence behind a word's level: its memory state now and its latest graded exercises. */
public record VocabularyWordHistoryResponse(Long vocabularyId, String word, LearningStatus status, Integer recallPct,
                                            BigDecimal stabilityDays, LocalDateTime nextReviewAt,
                                            int typedCorrectCount, int usageCorrectCount, List<Entry> answers) {

    public record Entry(LocalDateTime answeredAt, Long sessionId, VocabularyExerciseType exerciseType,
                        VocabularyExerciseGroup exerciseGroup, boolean correct, boolean hinted,
                        ReviewRating rating) {
    }
}
