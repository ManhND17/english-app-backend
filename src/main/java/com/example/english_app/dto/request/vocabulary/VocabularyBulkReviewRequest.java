package com.example.english_app.dto.request.vocabulary;

import com.example.english_app.entity.enums.VocabularyReviewAction;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record VocabularyBulkReviewRequest(
        @NotEmpty(message = "Vui lòng chọn từ vựng cần duyệt")
        @Size(max = 200, message = "Mỗi lần duyệt tối đa 200 từ")
        List<@NotNull Long> ids,
        @NotNull(message = "Vui lòng chọn duyệt hoặc từ chối")
        VocabularyReviewAction action,
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason) {
}
