package com.example.english_app.service.vocabulary;

import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.dto.request.vocabulary.VocabularyBulkReviewRequest;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import com.example.english_app.entity.enums.VocabularyReviewAction;
import com.example.english_app.entity.enums.PartOfSpeech;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VocabularyModerationServiceTest {

    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final VocabularyImportBatchRepository batchRepository = mock(VocabularyImportBatchRepository.class);
    private final VocabularyImportItemRepository itemRepository = mock(VocabularyImportItemRepository.class);
    private final VocabularyService vocabularyService = mock(VocabularyService.class);
    private final ContentAuthorAccess authorAccess = mock(ContentAuthorAccess.class);
    private final VocabularyContentProperties properties = new VocabularyContentProperties();
    private final VocabularyModerationService service = new VocabularyModerationService(vocabularyRepository,
            batchRepository, itemRepository, vocabularyService, authorAccess, properties);

    private final User reviewer = User.builder().id(1L).role(Role.ADMIN).build();
    private final User teacher = User.builder().id(2L).role(Role.TEACHER).build();

    @BeforeEach
    void setUp() {
        when(authorAccess.currentUser()).thenReturn(reviewer);
        when(vocabularyService.toResponse(any(), isNull())).thenAnswer(call -> VocabularyResponse.builder()
                .id(((Vocabulary) call.getArgument(0)).getId()).build());
    }

    @Test
    void approvingPublishesTheWordAndRecordsTheReviewer() {
        Vocabulary word = pending(10L).build();
        when(vocabularyRepository.findForReview(10L)).thenReturn(Optional.of(word));

        service.approve(10L, " looks good ");

        assertThat(word.getStatus()).isEqualTo(VocabularyStatus.PUBLISHED);
        assertThat(word.getPublishedAt()).isNotNull();
        assertThat(word.getReviewedBy()).isSameAs(reviewer);
        assertThat(word.getReviewedAt()).isNotNull();
        assertThat(word.getReviewNote()).isEqualTo("looks good");
    }

    @Test
    void approvingAWordThatIsNotPendingIsAConflict() {
        when(vocabularyRepository.findForReview(10L))
                .thenReturn(Optional.of(pending(10L).status(VocabularyStatus.DRAFT).build()));

        AppException error = assertThrows(AppException.class, () -> service.approve(10L, null));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_NOT_PENDING_REVIEW);
    }

    @Test
    void theLastEditorCannotApproveTheirOwnWork() {
        Vocabulary word = pending(10L).createdBy(teacher).updatedBy(reviewer).build();
        when(vocabularyRepository.findForReview(10L)).thenReturn(Optional.of(word));

        AppException error = assertThrows(AppException.class, () -> service.approve(10L, null));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_SELF_APPROVAL_FORBIDDEN);
        assertThat(word.getStatus()).isEqualTo(VocabularyStatus.PENDING_REVIEW);
    }

    @Test
    void theAuthorCannotApproveAWordNobodyEditedSince() {
        when(vocabularyRepository.findForReview(10L))
                .thenReturn(Optional.of(pending(10L).createdBy(reviewer).updatedBy(null).build()));

        AppException error = assertThrows(AppException.class, () -> service.approve(10L, null));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_SELF_APPROVAL_FORBIDDEN);
    }

    @Test
    void selfApprovalIsAllowedWhenTheDistinctApproverRuleIsOff() {
        properties.getReview().setRequireDistinctApprover(false);
        Vocabulary word = pending(10L).updatedBy(reviewer).build();
        when(vocabularyRepository.findForReview(10L)).thenReturn(Optional.of(word));

        service.approve(10L, null);

        assertThat(word.getStatus()).isEqualTo(VocabularyStatus.PUBLISHED);
    }

    @Test
    void reviewingAnImportedWordOneByOneCountsTowardsTheBatchSample() {
        Vocabulary word = pending(10L).importBatch(batch(5L, 0)).build();
        when(vocabularyRepository.findForReview(10L)).thenReturn(Optional.of(word));

        service.reject(10L, "Nghĩa sai");

        assertThat(word.getStatus()).isEqualTo(VocabularyStatus.REJECTED);
        assertThat(word.getReviewNote()).isEqualTo("Nghĩa sai");
        verify(batchRepository).incrementManualReviewed(5L);
    }

    @Test
    void bulkApprovalRefusesFlaggedWords() {
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(
                pending(10L).build(),
                pending(11L).qualityFlags(EnumSet.of(VocabularyQualityFlag.AI_GENERATED)).build()));

        AppException error = assertThrows(AppException.class, () -> service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(10L, 11L), VocabularyReviewAction.APPROVE, null)));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_BULK_REVIEW_FLAGGED);
    }

    @Test
    void bulkApprovalPublishesFlaggedWordsWhenTheDeploymentAllowsIt() {
        properties.getReview().setBulkApproveFlagged(true);
        Vocabulary flagged = pending(11L).qualityFlags(EnumSet.of(VocabularyQualityFlag.AI_GENERATED)).build();
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(flagged));

        var result = service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(11L), VocabularyReviewAction.APPROVE, null));

        assertThat(result.count()).isEqualTo(1);
        assertThat(flagged.getStatus()).isEqualTo(VocabularyStatus.PUBLISHED);
        assertThat(flagged.getQualityFlags()).containsExactly(VocabularyQualityFlag.AI_GENERATED);
    }

    @Test
    void bulkApprovalOfFlaggedWordsStillWaitsForTheManualSample() {
        properties.getReview().setBulkApproveFlagged(true);
        Vocabulary flagged = pending(11L).importBatch(batch(5L, 3))
                .qualityFlags(EnumSet.of(VocabularyQualityFlag.TOPIC_UNCERTAIN)).build();
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(flagged));
        when(itemRepository.countByStatus(anyCollection())).thenReturn(List.of(count(5L, 300)));

        AppException error = assertThrows(AppException.class, () -> service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(11L), VocabularyReviewAction.APPROVE, null)));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_BULK_REVIEW_SAMPLE_REQUIRED);
    }

    @Test
    void bulkApprovalOfImportedWordsWaitsForTheManualSample() {
        VocabularyImportBatch batch = batch(5L, 19);
        when(vocabularyRepository.findAllForReview(anyCollection()))
                .thenReturn(List.of(pending(10L).importBatch(batch).build()));
        when(itemRepository.countByStatus(anyCollection())).thenReturn(List.of(count(5L, 300)));

        AppException error = assertThrows(AppException.class, () -> service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(10L), VocabularyReviewAction.APPROVE, null)));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_BULK_REVIEW_SAMPLE_REQUIRED);
    }

    @Test
    void bulkApprovalPublishesEveryWordOnceTheSampleIsReviewed() {
        Vocabulary first = pending(10L).importBatch(batch(5L, 20)).build();
        Vocabulary second = pending(11L).importBatch(first.getImportBatch()).build();
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(first, second));
        when(itemRepository.countByStatus(anyCollection())).thenReturn(List.of(count(5L, 300)));

        var result = service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(10L, 11L), VocabularyReviewAction.APPROVE, null));

        assertThat(result.count()).isEqualTo(2);
        assertThat(first.getStatus()).isEqualTo(VocabularyStatus.PUBLISHED);
        assertThat(second.getStatus()).isEqualTo(VocabularyStatus.PUBLISHED);
        verify(batchRepository, never()).incrementManualReviewed(any());
    }

    @Test
    void bulkRejectionNeedsAReason() {
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(pending(10L).build()));

        AppException error = assertThrows(AppException.class, () -> service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(10L), VocabularyReviewAction.REJECT, " ")));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void bulkReviewOfAMissingWordIsNotFound() {
        when(vocabularyRepository.findAllForReview(anyCollection())).thenReturn(List.of(pending(10L).build()));

        AppException error = assertThrows(AppException.class, () -> service.bulkReview(
                new VocabularyBulkReviewRequest(List.of(10L, 99L), VocabularyReviewAction.APPROVE, null)));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_NOT_FOUND);
    }

    @Test
    void requiredSampleIsAShareOfTheBatchWithAFloorButNeverMoreThanTheBatch() {
        assertThat(VocabularyModerationService.requiredSample(300, 5, 20)).isEqualTo(20);
        assertThat(VocabularyModerationService.requiredSample(1000, 5, 20)).isEqualTo(50);
        assertThat(VocabularyModerationService.requiredSample(1001, 5, 20)).isEqualTo(51);
        assertThat(VocabularyModerationService.requiredSample(8, 5, 20)).isEqualTo(8);
        assertThat(VocabularyModerationService.requiredSample(0, 5, 20)).isZero();
    }

    @Test
    void approvalRefusesAWordWithoutPartOfSpeech() {
        Vocabulary word = pending(10L).partsOfSpeech(new java.util.ArrayList<>()).build();
        when(vocabularyRepository.findForReview(10L)).thenReturn(Optional.of(word));

        AppException error = assertThrows(AppException.class, () -> service.approve(10L, null));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_PART_OF_SPEECH_REQUIRED);
        assertThat(word.getStatus()).isEqualTo(VocabularyStatus.PENDING_REVIEW);
    }

    private Vocabulary.VocabularyBuilder pending(Long id) {
        return Vocabulary.builder().id(id).word("word" + id).status(VocabularyStatus.PENDING_REVIEW)
                .partsOfSpeech(new java.util.ArrayList<>(List.of(PartOfSpeech.NOUN)))
                .createdBy(teacher).updatedBy(teacher);
    }

    private static VocabularyImportBatch batch(Long id, int manualReviewed) {
        return VocabularyImportBatch.builder().id(id).manualReviewedCount(manualReviewed).build();
    }

    private static VocabularyImportItemRepository.StatusCount count(Long batchId, long created) {
        return new VocabularyImportItemRepository.StatusCount() {
            @Override
            public Long getBatchId() {
                return batchId;
            }

            @Override
            public VocabularyImportItemStatus getStatus() {
                return VocabularyImportItemStatus.CREATED;
            }

            @Override
            public long getTotal() {
                return created;
            }
        };
    }
}
