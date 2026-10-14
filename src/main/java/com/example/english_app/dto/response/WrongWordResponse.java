package com.example.english_app.dto.response;

/** How many questions of a word the student answered wrong; built directly by the repository query. */
public record WrongWordResponse(Long vocabularyId, String word, Long wrongAnswers) {
}
