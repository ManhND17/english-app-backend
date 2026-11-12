package com.example.english_app.event.chat;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** A conversation was created, renamed, or its membership changed; these users should refresh it. */
@Getter
@Builder
public class ChatConversationChangedEvent {
    private final Long conversationId;
    private final List<Long> userIds;
}
