package com.example.english_app.event.chat;

import com.example.english_app.dto.chat.ChatMessageResponse;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ChatMessageCreatedEvent {
    private final Long messageId;
    private final Long conversationId;
    private final Long senderId;
    private final Long recipientId;
    private final String senderName;
    private final String content;
    private final String attachmentUrl;
    private final ChatMessageResponse messageResponse;
}

