package com.example.english_app.service.vocabulary;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.dto.request.vocabulary.VocabularyBulkReviewRequest;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyBulkReviewResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.VocabularyReviewAction;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.VocabularyImportBatchRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportItemRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.example.english_app.entity.enums.VocabularyImportItemStatus.CREATED;

/**
 * Maker-checker review of vocabulary: only an admin publishes, never the last editor of the word, and a word imported
 * in bulk can be approved in bulk only once enough words of its batch were reviewed one by one.
 */
@Service
@RequiredArgsConstructor
public class VocabularyModerationService {

    private final VocabularyRepository vocabularyRepository;
    private final VocabularyImportBatchRepository batchRepository;
    private final VocabularyImportItemRepository itemRepository;
    private final VocabularyService vocabularyService;
    private final ContentAuthorAccess authorAccess;
    private final VocabularyContentProperties properties;

    @Transactional
    @AdminAudited(action = AdminAuditAction.VOCABULARY_APPROVED, targetId = "#vocabularyId", targetLabel = "#result.word")
    public VocabularyResponse approve(Long vocabularyId, String note) {
        User reviewer = authorAccess.currentUser();
        Vocabulary vocabulary = vocabularyRepository.findForReview(vocabularyId)
                .orElseThrow(ErrorCode.VOCABULARY_NOT_FOUND::toException);
        requirePending(List.of(vocabulary));
        requirePartOfSpeech(List.of(vocabulary));
        requireDistinctApprover(reviewer, List.of(vocabulary));
        publish(vocabulary, reviewer, note, AppTimeZone.now());
        countManualReview(vocabulary);
        return vocabularyService.toResponse(vocabulary, null);
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.VOCABULARY_REJECTED, targetId = "#vocabularyId", targetLabel = "#result.word",
            detail = "#reason")
    public VocabularyResponse reject(Long vocabularyId, String reason) {
        User reviewer = authorAccess.currentUser();
        Vocabulary vocabulary = vocabularyRepository.findForReview(vocabularyId)
                .orElseThrow(ErrorCode.VOCABULARY_NOT_FOUND::toException);
        requirePending(List.of(vocabulary));
        markRejected(vocabulary, reviewer, reason, AppTimeZone.now());
        countManualReview(vocabulary);
        return vocabularyService.toResponse(vocabulary, null);
    }

    @Transactional
    @AdminAudited(action = AdminAuditAction.VOCABULARY_BULK_REVIEWED,
            detail = "#request.action().name() + ' ' + #result.count() + ' từ'")
    public VocabularyBulkReviewResponse bulkReview(VocabularyBulkReviewRequest request) {
        User reviewer = authorAccess.currentUser();
        Set<Long> ids = new LinkedHashSet<>(request.ids());
        List<Vocabulary> words = vocabularyRepository.findAllForReview(ids);
        if (words.size() != ids.size()) {
            throw ErrorCode.VOCABULARY_NOT_FOUND.toException();
        }
        requirePending(words);
        LocalDateTime now = AppTimeZone.now();
        if (request.action() == VocabularyReviewAction.APPROVE) {
            if (!properties.getReview().isBulkApproveFlagged()) {
                requireUnflagged(words);
            }
            requirePartOfSpeech(words);
            requireDistinctApprover(reviewer, words);
            requireSampleReviewed(words);
            words.forEach(word -> publish(word, reviewer, null, now));
        } else {
            if (request.reason() == null || request.reason().isBlank()) {
                throw new AppException(ErrorCode.VALIDATION_FAILED, "Vui lòng nhập lý do từ chối");
            }
            words.forEach(word -> markRejected(word, reviewer, request.reason().strip(), now));
        }
        List<Long> reviewedIds = words.stream().map(Vocabulary::getId).toList();
        return new VocabularyBulkReviewResponse(request.action(), reviewedIds.size(), reviewedIds);
    }

    public static int requiredSample(long createdCount, int percent, int minimum) {
        long byShare = (createdCount * percent + 99) / 100;
        return (int) Math.min(createdCount, Math.max(minimum, byShare));
    }

    private static void requirePending(Collection<Vocabulary> words) {
        List<Long> notPending = words.stream()
                .filter(word -> word.getStatus() != VocabularyStatus.PENDING_REVIEW)
                .map(Vocabulary::getId)
                .toList();
        if (!notPending.isEmpty()) {
            throw new AppException(ErrorCode.VOCABULARY_NOT_PENDING_REVIEW, Map.of("ids", notPending));
        }
    }

    private static void requirePartOfSpeech(Collection<Vocabulary> words) {
        List<Long> missing = words.stream()
                .filter(word -> word.getPartsOfSpeech() == null || word.getPartsOfSpeech().isEmpty())
                .map(Vocabulary::getId)
                .toList();
        if (!missing.isEmpty()) {
            throw new AppException(ErrorCode.VOCABULARY_PART_OF_SPEECH_REQUIRED, Map.of("ids", missing));
        }
    }

    private static void requireUnflagged(Collection<Vocabulary> words) {
        List<Long> flagged = words.stream()
                .filter(word -> word.getQualityFlags() != null && !word.getQualityFlags().isEmpty())
                .map(Vocabulary::getId)
                .toList();
        if (!flagged.isEmpty()) {
            throw new AppException(ErrorCode.VOCABULARY_BULK_REVIEW_FLAGGED, Map.of("ids", flagged));
        }
    }

    private void requireDistinctApprover(User reviewer, Collection<Vocabulary> words) {
        if (!properties.getReview().isRequireDistinctApprover()) {
            return;
        }
        List<Long> ownWork = words.stream()
                .filter(word -> word.lastEditor() != null && Objects.equals(word.lastEditor().getId(), reviewer.getId()))
                .map(Vocabulary::getId)
                .toList();
        if (!ownWork.isEmpty()) {
            throw new AppException(ErrorCode.VOCABULARY_SELF_APPROVAL_FORBIDDEN, Map.of("ids", ownWork));
        }
    }

    private void requireSampleReviewed(Collection<Vocabulary> words) {
        Map<Long, VocabularyImportBatch> batches = new LinkedHashMap<>();
        words.stream().map(Vocabulary::getImportBatch).filter(Objects::nonNull)
                .forEach(batch -> batches.putIfAbsent(batch.getId(), batch));
        if (batches.isEmpty()) {
            return;
        }
        Map<Long, Long> createdByBatch = new LinkedHashMap<>();
        itemRepository.countByStatus(batches.keySet()).stream()
                .filter(count -> count.getStatus() == CREATED)
                .forEach(count -> createdByBatch.put(count.getBatchId(), count.getTotal()));
        for (VocabularyImportBatch batch : batches.values()) {
            int required = requiredSample(createdByBatch.getOrDefault(batch.getId(), 0L),
                    properties.getReview().getBulkSamplePercent(), properties.getReview().getBulkSampleMin());
            if (batch.getManualReviewedCount() < required) {
                throw new AppException(ErrorCode.VOCABULARY_BULK_REVIEW_SAMPLE_REQUIRED, Map.of(
                        "batchId", batch.getId(),
                        "required", required,
                        "reviewed", batch.getManualReviewedCount()));
            }
        }
    }

    private static void publish(Vocabulary word, User reviewer, String note, LocalDateTime now) {
        word.setStatus(VocabularyStatus.PUBLISHED);
        if (word.getPublishedAt() == null) {
            word.setPublishedAt(now);
        }
        word.setReviewedBy(reviewer);
        word.setReviewedAt(now);
        word.setReviewNote(note == null || note.isBlank() ? null : note.strip());
    }

    private static void markRejected(Vocabulary word, User reviewer, String reason, LocalDateTime now) {
        word.setStatus(VocabularyStatus.REJECTED);
        word.setReviewedBy(reviewer);
        word.setReviewedAt(now);
        word.setReviewNote(reason.strip());
    }

    private void countManualReview(Vocabulary word) {
        if (word.getImportBatch() != null) {
            batchRepository.incrementManualReviewed(word.getImportBatch().getId());
        }
    }
}
