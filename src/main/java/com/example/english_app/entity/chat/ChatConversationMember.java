package com.example.english_app.entity.chat;

import com.example.english_app.entity.enums.ChatMemberRole;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** A participant of a conversation, with the id of the last message they have read. */
@Entity
@Table(name = "chat_conversation_members", uniqueConstraints = {
        @UniqueConstraint(name = "uk_chat_conversation_members", columnNames = {"conversation_id", "user_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatConversationMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private ChatConversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    @Builder.Default
    private ChatMemberRole role = ChatMemberRole.MEMBER;

    @Column(name = "last_read_id", nullable = false)
    @Builder.Default
    private Long lastReadId = 0L;

    @CreationTimestamp
    @Column(name = "joined_at", nullable = false, updatable = false)
    private LocalDateTime joinedAt;
}
