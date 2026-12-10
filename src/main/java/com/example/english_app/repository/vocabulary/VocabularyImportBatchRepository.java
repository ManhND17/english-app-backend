package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface VocabularyImportBatchRepository extends JpaRepository<VocabularyImportBatch, Long> {

    @EntityGraph(attributePaths = "createdBy")
    @Query("SELECT b FROM VocabularyImportBatch b")
    Page<VocabularyImportBatch> findPage(Pageable pageable);

    @EntityGraph(attributePaths = "createdBy")
    Optional<VocabularyImportBatch> findWithCreatorById(Long id);

    @Modifying
    @Query("UPDATE VocabularyImportBatch b SET b.manualReviewedCount = b.manualReviewedCount + 1 WHERE b.id = :batchId")
    void incrementManualReviewed(@Param("batchId") Long batchId);

    @Modifying
    @Query("UPDATE VocabularyImportBatch b SET b.status = com.example.english_app.entity.enums.VocabularyImportBatchStatus.RUNNING, "
            + "b.finishedAt = null WHERE b.id = :batchId")
    void markRunning(@Param("batchId") Long batchId);

    @Modifying
    @Query("UPDATE VocabularyImportBatch b SET b.status = com.example.english_app.entity.enums.VocabularyImportBatchStatus.DONE, "
            + "b.finishedAt = :finishedAt WHERE b.id = :batchId")
    void markDone(@Param("batchId") Long batchId, @Param("finishedAt") LocalDateTime finishedAt);
}
