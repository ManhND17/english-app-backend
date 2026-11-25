package com.example.english_app.repository.tutor;

import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorMessage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TutorMessageRepository extends JpaRepository<TutorMessage, Long> {

    Optional<TutorMessage> findByConversationIdAndClientMessageId(Long conversationId, String clientMessageId);

    List<TutorMessage> findByConversationIdOrderByIdDesc(Long conversationId, Pageable pageable);

    List<TutorMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Long conversationId, Long beforeId, Pageable pageable);

    /** Messages after {@code afterId} and before {@code beforeId}, oldest first. */
    @Query("""
            SELECT m FROM TutorMessage m
            WHERE m.conversationId = :conversationId AND m.id > :afterId AND m.id < :beforeId
            ORDER BY m.id
            """)
    List<TutorMessage> findBetween(@Param("conversationId") Long conversationId, @Param("afterId") Long afterId,
            @Param("beforeId") Long beforeId);

    long countByConversationIdAndIdGreaterThan(Long conversationId, Long afterId);

    @Query("""
            SELECT m FROM TutorMessage m
            WHERE m.id = :id AND m.conversationId IN
                  (SELECT c.id FROM TutorConversation c WHERE c.userId = :userId)
            """)
    Optional<TutorMessage> findOwned(@Param("id") Long id, @Param("userId") Long userId);

    boolean existsByConversationIdAndStatus(Long conversationId, TutorMessageStatus status);

    @Modifying
    @Query("UPDATE TutorMessage m SET m.content = :content, m.updatedAt = :at WHERE m.id = :id AND m.status = :streaming")
    int saveProgress(@Param("id") Long id, @Param("content") String content, @Param("at") LocalDateTime at,
            @Param("streaming") TutorMessageStatus streaming);

    @Modifying
    @Query("""
            UPDATE TutorMessage m SET m.status = :failed, m.updatedAt = :now
            WHERE m.status = :streaming AND m.updatedAt < :before
            """)
    int failStale(@Param("before") LocalDateTime before, @Param("now") LocalDateTime now,
            @Param("streaming") TutorMessageStatus streaming, @Param("failed") TutorMessageStatus failed);
}
