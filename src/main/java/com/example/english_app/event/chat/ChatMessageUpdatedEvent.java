package com.example.english_app.event.chat;

import com.example.english_app.dto.chat.ChatMessageResponse;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** A message was edited or recalled; every member should replace their copy. */
@Getter
@Builder
public class ChatMessageUpdatedEvent {
    private final Long conversationId;
    private final List<Long> memberIds;
    private final ChatMessageResponse messageResponse;
}
