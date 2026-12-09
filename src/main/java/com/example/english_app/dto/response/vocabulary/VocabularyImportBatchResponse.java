package com.example.english_app.dto.response.vocabulary;

import com.example.english_app.entity.enums.VocabularyImportBatchStatus;
import lombok.Builder;

import java.time.LocalDateTime;

/**
 * {@code processing} is false for a RUNNING batch whose worker stopped (server restart): retry resumes it. Bulk approval
 * of its words opens once {@code manualReviewedCount} reaches {@code requiredSampleCount}.
 */
@Builder
public record VocabularyImportBatchResponse(
        Long id,
        String fileName,
        VocabularyImportBatchStatus status,
        boolean processing,
        int totalCount,
        long pendingCount,
        long createdCount,
        long skippedCount,
        long failedCount,
        long invalidCount,
        int manualReviewedCount,
        int requiredSampleCount,
        Long createdById,
        String createdByName,
        LocalDateTime createdAt,
        LocalDateTime finishedAt) {
}
