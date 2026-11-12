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

    @EntityGraph(attributePaths = {"sender", "replyTo", "replyTo.sender"})
    Optional<ChatMessage> findBySenderIdAndClientMessageId(Long senderId, UUID clientMessageId);

    @EntityGraph(attributePaths = {"sender", "conversation", "replyTo", "replyTo.sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.id = :id")
    Optional<ChatMessage> findByIdWithDetails(@Param("id") Long id);

    /**
     * Newest-first window of messages strictly before {@code beforeId} (or the latest ones when null), never at or
     * below {@code minId} (the member's deleted history).
     */
    @EntityGraph(attributePaths = {"sender", "replyTo", "replyTo.sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId AND m.id > :minId "
            + "AND (:beforeId IS NULL OR m.id < :beforeId) ORDER BY m.id DESC")
    List<ChatMessage> findHistoryBefore(@Param("conversationId") Long conversationId,
                                        @Param("beforeId") Long beforeId,
                                        @Param("minId") Long minId, Pageable pageable);

    /** Oldest-first messages strictly after {@code afterId}. */
    @EntityGraph(attributePaths = {"sender", "replyTo", "replyTo.sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId AND m.id > :afterId ORDER BY m.id ASC")
    List<ChatMessage> findNewAfter(@Param("conversationId") Long conversationId,
                                   @Param("afterId") Long afterId, Pageable pageable);

    /** Keyword search over text and attachment names, newest first. {@code pattern} is a lower-cased LIKE pattern. */
    @EntityGraph(attributePaths = {"sender"})
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId AND m.id > :minId "
            + "AND m.deletedAt IS NULL "
            + "AND m.kind = com.example.english_app.entity.enums.ChatMessageKind.USER "
            + "AND (LOWER(m.content) LIKE :pattern ESCAPE '\\' "
            + "     OR LOWER(COALESCE(m.attachmentName, '')) LIKE :pattern ESCAPE '\\') "
            + "ORDER BY m.id DESC")
    List<ChatMessage> search(@Param("conversationId") Long conversationId,
                             @Param("pattern") String pattern,
                             @Param("minId") Long minId, Pageable pageable);

    @Query("SELECT MAX(m.id) FROM ChatMessage m WHERE m.conversation.id = :conversationId")
    Long findMaxId(@Param("conversationId") Long conversationId);

    @Query("SELECT COUNT(m) FROM ChatMessage m WHERE m.conversation.id = :conversationId "
            + "AND m.id > :lastReadId AND m.sender.id <> :userId AND m.deletedAt IS NULL "
            + "AND m.kind = com.example.english_app.entity.enums.ChatMessageKind.USER")
    long countUnread(@Param("conversationId") Long conversationId,
                     @Param("lastReadId") Long lastReadId, @Param("userId") Long userId);

    /** Unread messages across every conversation the user belongs to. */
    @Query("SELECT COUNT(m) FROM ChatMessage m, ChatConversationMember mem "
            + "WHERE mem.user.id = :userId AND m.conversation.id = mem.conversation.id "
            + "AND m.id > mem.lastReadId AND m.id > mem.clearedBeforeId "
            + "AND m.sender.id <> :userId AND m.deletedAt IS NULL "
            + "AND m.kind = com.example.english_app.entity.enums.ChatMessageKind.USER")
    long countTotalUnreadForUser(@Param("userId") Long userId);
}
