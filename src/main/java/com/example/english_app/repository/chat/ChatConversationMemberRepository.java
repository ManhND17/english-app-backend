package com.example.english_app.repository.chat;

import com.example.english_app.entity.chat.ChatConversationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ChatConversationMemberRepository extends JpaRepository<ChatConversationMember, Long> {

    Optional<ChatConversationMember> findByConversationIdAndUserId(Long conversationId, Long userId);

    boolean existsByConversationIdAndUserId(Long conversationId, Long userId);

    long countByConversationId(Long conversationId);

    @Query("SELECT m.user.id FROM ChatConversationMember m WHERE m.conversation.id = :conversationId")
    List<Long> findUserIdsByConversationId(@Param("conversationId") Long conversationId);

    /** Members of one conversation with their users, oldest first. */
    @Query("SELECT m FROM ChatConversationMember m JOIN FETCH m.user "
            + "WHERE m.conversation.id = :conversationId ORDER BY m.joinedAt ASC, m.id ASC")
    List<ChatConversationMember> findWithUserByConversationId(@Param("conversationId") Long conversationId);

    /** Members of several conversations with their users, for building a conversation list in one query. */
    @Query("SELECT m FROM ChatConversationMember m JOIN FETCH m.user "
            + "WHERE m.conversation.id IN :conversationIds ORDER BY m.joinedAt ASC, m.id ASC")
    List<ChatConversationMember> findWithUserByConversationIdIn(@Param("conversationIds") Collection<Long> conversationIds);
}
