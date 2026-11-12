package com.example.english_app.repository.chat;

import com.example.english_app.entity.chat.ChatConversation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {

    /** The direct conversation of a pair (stored in the two slots). */
    @EntityGraph(attributePaths = {"student", "teacher", "lastMessage"})
    Optional<ChatConversation> findByStudentIdAndTeacherId(Long studentId, Long teacherId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ChatConversation c WHERE c.id = :id")
    Optional<ChatConversation> findWithLockById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"student", "teacher", "lastMessage", "lastMessage.sender"})
    @Query("SELECT c FROM ChatConversation c WHERE c.id = :id")
    Optional<ChatConversation> findByIdWithUsers(@Param("id") Long id);

    /** Conversations the user is a member of, most recent activity first. */
    @EntityGraph(attributePaths = {"student", "teacher", "lastMessage", "lastMessage.sender"})
    @Query(value = "SELECT c FROM ChatConversation c "
            + "WHERE EXISTS (SELECT 1 FROM ChatConversationMember m WHERE m.conversation = c AND m.user.id = :userId) "
            + "ORDER BY c.lastMessageAt DESC NULLS LAST, c.id DESC",
            countQuery = "SELECT COUNT(c) FROM ChatConversation c "
            + "WHERE EXISTS (SELECT 1 FROM ChatConversationMember m WHERE m.conversation = c AND m.user.id = :userId)")
    Page<ChatConversation> findUserConversations(@Param("userId") Long userId, Pageable pageable);
}
