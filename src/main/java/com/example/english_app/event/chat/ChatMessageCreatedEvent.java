package com.example.english_app.event.chat;

import com.example.english_app.dto.chat.ChatMessageResponse;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class ChatMessageCreatedEvent {
    private final Long messageId;
    private final Long conversationId;
    private final Long senderId;
    /** Every member except the sender. */
    private final List<Long> recipientIds;
    private final String senderName;
    /** Group name for group chats, null for direct chats; used in push notification titles. */
    private final String conversationName;
    private final String content;
    private final String attachmentUrl;
    private final String attachmentType;
    private final ChatMessageResponse messageResponse;
}
