package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.vocabulary.VocabularyImportItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface VocabularyImportItemRepository extends JpaRepository<VocabularyImportItem, Long> {

    interface StatusCount {
        Long getBatchId();

        VocabularyImportItemStatus getStatus();

        long getTotal();
    }

    @Query("SELECT i.batch.id AS batchId, i.status AS status, COUNT(i) AS total FROM VocabularyImportItem i "
            + "WHERE i.batch.id IN :batchIds GROUP BY i.batch.id, i.status")
    List<StatusCount> countByStatus(@Param("batchIds") Collection<Long> batchIds);

    @Query("SELECT i.id FROM VocabularyImportItem i WHERE i.batch.id = :batchId "
            + "AND i.status = com.example.english_app.entity.enums.VocabularyImportItemStatus.PENDING ORDER BY i.id")
    List<Long> findPendingIds(@Param("batchId") Long batchId, Pageable pageable);

    @Query("SELECT i FROM VocabularyImportItem i WHERE i.batch.id = :batchId "
            + "AND (:status IS NULL OR i.status = :status)")
    Page<VocabularyImportItem> findByBatch(@Param("batchId") Long batchId,
            @Param("status") VocabularyImportItemStatus status, Pageable pageable);

    @Modifying
    @Query("UPDATE VocabularyImportItem i SET i.status = com.example.english_app.entity.enums.VocabularyImportItemStatus.PENDING, "
            + "i.error = null, i.processedAt = null WHERE i.batch.id = :batchId "
            + "AND i.status = com.example.english_app.entity.enums.VocabularyImportItemStatus.FAILED")
    int requeueFailed(@Param("batchId") Long batchId);
}
