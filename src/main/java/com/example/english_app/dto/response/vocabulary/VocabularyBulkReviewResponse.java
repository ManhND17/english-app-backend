package com.example.english_app.dto.response.vocabulary;

import com.example.english_app.entity.enums.VocabularyReviewAction;

import java.util.List;

public record VocabularyBulkReviewResponse(VocabularyReviewAction action, int count, List<Long> ids) {
}
