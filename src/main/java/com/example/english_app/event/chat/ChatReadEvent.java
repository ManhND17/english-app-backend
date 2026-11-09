package com.example.english_app.event.chat;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ChatReadEvent {
    private final Long conversationId;
    private final Long readerId;
    private final Long otherUserId;
    private final Long lastReadMessageId;
}

