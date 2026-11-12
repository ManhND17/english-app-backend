package com.example.english_app.dto.chat;

import com.example.english_app.entity.enums.ChatMessageKind;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageResponse {

    private Long id;
    private Long conversationId;
    private Long senderId;
    private String senderName;
    private String senderAvatar;
    private UUID clientMessageId;
    private String content;
    private String attachmentUrl;
    private String attachmentName;
    private String attachmentType;
    private Long attachmentSize;
    /** USER or SYSTEM (group event note). */
    private ChatMessageKind kind;
    private ChatReplyPreview replyTo;
    private LocalDateTime editedAt;
    /** True once the sender recalled it; content and attachment are then empty. */
    private boolean deleted;
    private LocalDateTime createdAt;
    private boolean isMine;
}
