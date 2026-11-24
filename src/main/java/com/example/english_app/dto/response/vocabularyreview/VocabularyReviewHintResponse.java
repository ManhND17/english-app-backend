package com.example.english_app.dto.response.vocabularyreview;

import com.fasterxml.jackson.databind.JsonNode;

/** Typed exercises: {@code firstLetter}, {@code wordLengths}; choice exercises: {@code removedKeys}. */
public record VocabularyReviewHintResponse(int position, JsonNode hint) {
}
