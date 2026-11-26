package com.example.english_app.repository.tutor;

import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorMessage;
import java.time.LocalDateTime;
import java.util.Collection;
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

    interface StaleAnswer {
        Long getId();

        Long getConversationId();

        Long getUserId();

        String getContent();
    }

    /**
     * Answers no instance has written to since {@code before}, locked so a late finish waits and then sees them
     * FAILED; rows another job holds are skipped.
     */
    @Query(value = """
            SELECT m.id AS id, m.conversation_id AS conversationId, c.user_id AS userId, m.content AS content
            FROM ai_message m JOIN ai_conversation c ON c.id = m.conversation_id
            WHERE m.status = 'STREAMING' AND m.updated_at < :before
            FOR UPDATE OF m SKIP LOCKED
            """, nativeQuery = true)
    List<StaleAnswer> lockStale(@Param("before") LocalDateTime before);

    @Modifying
    @Query("UPDATE TutorMessage m SET m.status = :failed, m.updatedAt = :now WHERE m.id IN :ids")
    int markFailed(@Param("ids") Collection<Long> ids, @Param("failed") TutorMessageStatus failed,
            @Param("now") LocalDateTime now);
}
