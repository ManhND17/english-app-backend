package com.example.english_app.entity.chat;

import com.example.english_app.entity.enums.ChatMessageKind;
import com.example.english_app.entity.user.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "chat_messages", uniqueConstraints = {
        @UniqueConstraint(name = "uk_chat_messages_sender_client", columnNames = {"sender_id", "client_message_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private ChatConversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(name = "client_message_id", nullable = false)
    private UUID clientMessageId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "attachment_url", length = 1000)
    private String attachmentUrl;

    /** Original file name shown to the recipient. */
    @Column(name = "attachment_name", length = 255)
    private String attachmentName;

    /** Coarse kind of the attachment: IMAGE, VIDEO, AUDIO or FILE. */
    @Column(name = "attachment_type", length = 20)
    private String attachmentType;

    /** File size in bytes. */
    @Column(name = "attachment_size")
    private Long attachmentSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    @Builder.Default
    private ChatMessageKind kind = ChatMessageKind.USER;

    /** The message this one replies to, if any. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_id")
    private ChatMessage replyTo;

    @Column(name = "edited_at")
    private LocalDateTime editedAt;

    /** Set when the sender recalls the message; its content and attachment are cleared. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}

