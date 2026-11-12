package com.example.english_app.entity.chat;

import com.example.english_app.entity.enums.ChatConversationType;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * A chat thread. Participants and their read pointers live in {@link ChatConversationMember}.
 * Direct chats also keep their pair in {@code student}/{@code teacher} (used as two generic slots)
 * so the pair stays unique; group chats leave both empty.
 */
@Entity
@Table(name = "chat_conversations", uniqueConstraints = {
        @UniqueConstraint(name = "uk_chat_conversations_student_teacher", columnNames = {"student_id", "teacher_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    @Builder.Default
    private ChatConversationType type = ChatConversationType.DIRECT;

    /** Group name; null for direct chats. */
    @Column(name = "name", length = 150)
    private String name;

    @Column(name = "avatar_url", length = 1000)
    private String avatarUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id")
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_message_id")
    private ChatMessage lastMessage;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public boolean isGroup() {
        return type == ChatConversationType.GROUP;
    }
}
