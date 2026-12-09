package com.example.english_app.dto.request.vocabulary;

import jakarta.validation.constraints.Size;

public record VocabularyApproveRequest(
        @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
        String note) {
}
