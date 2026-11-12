package com.example.english_app.service.chat;

import com.example.english_app.event.chat.ChatConversationChangedEvent;
import com.example.english_app.event.chat.ChatMessageCreatedEvent;
import com.example.english_app.event.chat.ChatMessageUpdatedEvent;
import com.example.english_app.event.chat.ChatReadEvent;
import com.example.english_app.realtime.RealtimePublisher;
import com.example.english_app.realtime.RealtimeSessionRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class ChatEventListener {

    static final String EVENT_MESSAGE = "chat.message";
    static final String EVENT_MESSAGE_UPDATED = "chat.message.updated";
    static final String EVENT_READ = "chat.read";
    static final String EVENT_CONVERSATION_UPDATED = "chat.conversation.updated";

    private final RealtimePublisher realtimePublisher;
    private final RealtimeSessionRegistry sessionRegistry;
    private final ChatNotificationService chatNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(ChatMessageCreatedEvent event) {
        log.debug("Delivering chat message {} (sender: {}, recipients: {})",
                event.getMessageId(), event.getSenderId(), event.getRecipientIds());

        // Sender too, so their other devices stay in sync.
        realtimePublisher.sendToUser(event.getSenderId(), EVENT_MESSAGE, event.getMessageResponse());

        String title = event.getConversationName() != null && !event.getConversationName().isBlank()
                ? event.getSenderName() + " • " + event.getConversationName()
                : event.getSenderName();

        for (Long recipientId : event.getRecipientIds()) {
            realtimePublisher.sendToUser(recipientId, EVENT_MESSAGE, event.getMessageResponse());
            if (!sessionRegistry.isOnline(recipientId)) {
                chatNotificationService.sendOfflinePush(
                        recipientId,
                        title,
                        event.getContent(),
                        event.getAttachmentUrl(),
                        event.getAttachmentType(),
                        event.getConversationId());
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageUpdated(ChatMessageUpdatedEvent event) {
        for (Long memberId : event.getMemberIds()) {
            realtimePublisher.sendToUser(memberId, EVENT_MESSAGE_UPDATED, event.getMessageResponse());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageRead(ChatReadEvent event) {
        Map<String, Object> data = Map.of(
                "conversationId", event.getConversationId(),
                "readerId", event.getReaderId(),
                "lastReadMessageId", event.getLastReadMessageId());
        for (Long userId : event.getOtherUserIds()) {
            realtimePublisher.sendToUser(userId, EVENT_READ, data);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConversationChanged(ChatConversationChangedEvent event) {
        Map<String, Object> data = Map.of("conversationId", event.getConversationId());
        for (Long userId : event.getUserIds()) {
            realtimePublisher.sendToUser(userId, EVENT_CONVERSATION_UPDATED, data);
        }
    }
}
