package com.example.english_app.dto.response.vocabularyreview;

import com.example.english_app.entity.enums.ReviewRating;
import com.example.english_app.entity.enums.VocabularyExerciseGroup;
import com.example.english_app.entity.enums.VocabularyExerciseType;
import com.example.english_app.entity.enums.VocabularyReviewMode;
import com.example.english_app.entity.enums.VocabularyReviewStatus;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

/** A review session in play order; answers of unanswered exercises are never included. */
public record VocabularyReviewSessionResponse(Long id, VocabularyReviewMode mode, VocabularyReviewStatus status,
                                              int wordCount, int exerciseCount, int correctCount, int xpEarned,
                                              LocalDateTime startedAt, LocalDateTime expiresAt,
                                              LocalDateTime completedAt, Integer currentPosition,
                                              List<Exercise> exercises) {

    /** {@code hintAvailable}: the learner may ask for a hint (it then counts as Hard). */
    public record Exercise(int position, VocabularyExerciseType exerciseType, VocabularyExerciseGroup exerciseGroup,
                           JsonNode question, boolean hintProvided, boolean hintAvailable, List<Long> vocabularyIds,
                           Result result) {
    }

    /** {@code expectedAnswer} is the right key or word; a matching exercise reports each pair instead. */
    public record Result(String answer, boolean correct, String expectedAnswer, List<PairResult> pairs,
                         ReviewRating rating, int xpEarned) {
    }

    public record PairResult(Long vocabularyId, String answeredKey, String expectedKey, boolean correct) {
    }
}
