package com.example.english_app.repository.tutor;

import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.tutor.TutorDocument;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TutorDocumentRepository extends JpaRepository<TutorDocument, Long> {

    Optional<TutorDocument> findByMaterialId(Long materialId);

    List<TutorDocument> findByMaterialIdIn(Collection<Long> materialIds);

    List<TutorDocument> findByConversationIdOrderById(Long conversationId);

    long countByConversationId(Long conversationId);

    @Query("SELECT d.id FROM TutorDocument d WHERE d.status = :status ORDER BY d.id")
    List<Long> findIdsByStatus(@Param("status") TutorDocumentStatus status);

    /** Moves one PENDING document to PROCESSING; 0 when another worker took it first. */
    @Modifying
    @Query("""
            UPDATE TutorDocument d SET d.status = :processing, d.attempts = d.attempts + 1, d.updatedAt = :now
            WHERE d.id = :id AND d.status = :pending
            """)
    int claim(@Param("id") Long id, @Param("now") LocalDateTime now,
            @Param("pending") TutorDocumentStatus pending, @Param("processing") TutorDocumentStatus processing);

    /** Course materials that failed or were cut off by a restart go back to the queue while attempts remain. */
    @Modifying
    @Query("""
            UPDATE TutorDocument d SET d.status = :pending, d.updatedAt = :now
            WHERE d.kind = :material
              AND ((d.status = :failed AND d.attempts < :maxAttempts)
                   OR (d.status = :processing AND d.updatedAt < :stuckBefore))
            """)
    int requeueMaterials(@Param("now") LocalDateTime now, @Param("stuckBefore") LocalDateTime stuckBefore,
            @Param("maxAttempts") int maxAttempts, @Param("material") TutorDocumentKind material,
            @Param("pending") TutorDocumentStatus pending, @Param("failed") TutorDocumentStatus failed,
            @Param("processing") TutorDocumentStatus processing);

    /** Kept only if the file did not change while the summary was written. */
    @Modifying
    @Query("""
            UPDATE TutorDocument d SET d.summary = :summary, d.summaryFileHash = :hash
            WHERE d.id = :id AND d.fileHash = :hash
            """)
    int saveSummary(@Param("id") Long id, @Param("summary") String summary, @Param("hash") String hash);

    @Query("SELECT d FROM TutorDocument d WHERE d.kind = :attachment AND d.expiresAt < :now")
    List<TutorDocument> findExpiredAttachments(@Param("now") LocalDateTime now,
            @Param("attachment") TutorDocumentKind attachment);

    @Query("SELECT d.status, COUNT(d) FROM TutorDocument d GROUP BY d.status")
    List<Object[]> countByStatus();
}
