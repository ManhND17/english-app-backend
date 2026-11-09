package com.example.english_app.service.chat;

import com.example.english_app.event.chat.ChatMessageCreatedEvent;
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

    private final RealtimePublisher realtimePublisher;
    private final RealtimeSessionRegistry sessionRegistry;
    private final ChatNotificationService chatNotificationService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageCreated(ChatMessageCreatedEvent event) {
        log.debug("Delivering chat message {} to participants (sender: {}, recipient: {})",
                event.getMessageId(), event.getSenderId(), event.getRecipientId());

        // 1. Deliver to sender (supports multi-device sync)
        realtimePublisher.sendToUser(event.getSenderId(), "chat.message", event.getMessageResponse());

        // 2. Deliver to recipient
        realtimePublisher.sendToUser(event.getRecipientId(), "chat.message", event.getMessageResponse());

        // 3. If recipient is offline, send FCM push notification
        boolean online = sessionRegistry.isOnline(event.getRecipientId());
        if (!online) {
            log.debug("Recipient {} is offline, triggering FCM push", event.getRecipientId());
            chatNotificationService.sendOfflinePush(
                    event.getRecipientId(),
                    event.getSenderName(),
                    event.getContent(),
                    event.getAttachmentUrl(),
                    event.getConversationId()
            );
        } else {
            log.debug("Recipient {} is online via WebSocket, skipping FCM push", event.getRecipientId());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onMessageRead(ChatReadEvent event) {
        log.debug("Delivering chat.read event for conversation {} to user {}",
                event.getConversationId(), event.getOtherUserId());

        Map<String, Object> data = Map.of(
                "conversationId", event.getConversationId(),
                "readerId", event.getReaderId(),
                "lastReadMessageId", event.getLastReadMessageId()
        );

        realtimePublisher.sendToUser(event.getOtherUserId(), "chat.read", data);
    }
}

