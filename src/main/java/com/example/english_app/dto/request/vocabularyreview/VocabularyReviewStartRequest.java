package com.example.english_app.dto.request.vocabularyreview;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Both optional: the number of words defaults to the configured session size; topicId limits the due words. */
public record VocabularyReviewStartRequest(@Min(1) @Max(20) Integer words, Short topicId) {
}
