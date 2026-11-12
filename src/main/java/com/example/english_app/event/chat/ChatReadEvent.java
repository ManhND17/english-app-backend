package com.example.english_app.event.chat;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class ChatReadEvent {
    private final Long conversationId;
    private final Long readerId;
    /** Every other member, who should update the reader's "seen" pointer. */
    private final List<Long> otherUserIds;
    private final Long lastReadMessageId;
}
