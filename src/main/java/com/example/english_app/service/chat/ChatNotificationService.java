package com.example.english_app.service.chat;

import com.example.english_app.entity.notification.UserDeviceToken;
import com.example.english_app.repository.notification.UserDeviceTokenRepository;
import com.example.english_app.service.notification.FcmService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatNotificationService {

    private final FcmService fcmService;
    private final UserDeviceTokenRepository userDeviceTokenRepository;
    private final ObjectMapper objectMapper;

    public void sendOfflinePush(Long recipientId, String senderName, String content, String attachmentUrl,
                                String attachmentType, Long conversationId) {
        if (recipientId == null) {
            return;
        }

        List<UserDeviceToken> tokens = userDeviceTokenRepository.findByUserId(recipientId);
        if (tokens.isEmpty()) {
            log.debug("No FCM device tokens found for offline user {}", recipientId);
            return;
        }

        String title = senderName != null && !senderName.isBlank() ? senderName : "Tin nhắn mới";
        String body;
        if (content != null && !content.isBlank()) {
            body = content.length() > 100 ? content.substring(0, 97) + "..." : content;
        } else if (attachmentUrl != null && !attachmentUrl.isBlank()) {
            body = ChatPreviewText.forAttachment(attachmentType);
        } else {
            body = "Bạn có tin nhắn mới";
        }

        ObjectNode target = objectMapper.createObjectNode();
        target.put("route", "CHAT");
        target.put("conversationId", conversationId);

        for (UserDeviceToken deviceToken : tokens) {
            // Peer messaging is unavailable on iOS. APNs could display a push even when the app is closed.
            if ("IOS".equalsIgnoreCase(deviceToken.getDeviceType())) {
                continue;
            }
            try {
                boolean valid = fcmService.sendToken(
                        deviceToken.getToken(),
                        title,
                        body,
                        conversationId,
                        "CHAT_MESSAGE",
                        target
                );
                if (!valid) {
                    log.info("Deleting expired FCM token for user {}", recipientId);
                    userDeviceTokenRepository.delete(deviceToken);
                }
            } catch (Exception e) {
                log.warn("Failed to send offline chat FCM to user {}: {}", recipientId, e.getMessage());
            }
        }
    }
}

