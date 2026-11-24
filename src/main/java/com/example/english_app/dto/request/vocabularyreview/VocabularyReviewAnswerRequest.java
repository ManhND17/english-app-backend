package com.example.english_app.dto.request.vocabularyreview;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * {@code answer} is an option key or the typed word; a matching exercise sends {@code pairs} instead.
 * {@code responseMs}: time to answer, for typed exercises until the first character.
 */
public record VocabularyReviewAnswerRequest(@Size(max = 500) String answer, @Valid @Size(max = 6) List<Pair> pairs,
                                            @Min(0) Integer responseMs) {

    public record Pair(@NotNull Long vocabularyId, @NotBlank @Size(max = 2) String key) {
    }
}
