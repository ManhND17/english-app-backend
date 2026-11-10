package com.example.english_app.repository.chat;

import com.example.english_app.entity.chat.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @EntityGraph(attributePaths = {"sender"})
    Optional<ChatMessage> findBySenderIdAndClientMessageId(Long senderId, UUID clientMessageId);

    @EntityGraph(attributePaths = {"sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId AND (:beforeId IS NULL OR m.id < :beforeId) ORDER BY m.id DESC")
    List<ChatMessage> findHistoryBefore(@Param("conversationId") Long conversationId, @Param("beforeId") Long beforeId, Pageable pageable);

    @EntityGraph(attributePaths = {"sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId AND m.id > :afterId ORDER BY m.id ASC")
    List<ChatMessage> findNewAfter(@Param("conversationId") Long conversationId, @Param("afterId") Long afterId, Pageable pageable);

    @Query("SELECT COUNT(m) FROM ChatMessage m WHERE m.conversation.id = :conversationId AND m.id > :lastReadId AND m.sender.id <> :userId")
    long countUnread(@Param("conversationId") Long conversationId, @Param("lastReadId") Long lastReadId, @Param("userId") Long userId);

    @Query("SELECT COUNT(m) FROM ChatMessage m JOIN m.conversation c " +
           "WHERE ((c.student.id = :userId AND m.id > c.studentLastReadId AND m.sender.id <> :userId) " +
           "   OR  (c.teacher.id = :userId AND m.id > c.teacherLastReadId AND m.sender.id <> :userId))")
    long countTotalUnreadForUser(@Param("userId") Long userId);
}

