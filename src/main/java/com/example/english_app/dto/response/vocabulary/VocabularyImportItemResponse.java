package com.example.english_app.dto.response.vocabulary;

import com.example.english_app.entity.enums.VocabularyImportItemStatus;

import java.time.LocalDateTime;

public record VocabularyImportItemResponse(
        Long id,
        int lineNo,
        String word,
        VocabularyImportItemStatus status,
        String error,
        Long vocabularyId,
        LocalDateTime processedAt) {
}
