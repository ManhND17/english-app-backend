package com.example.english_app.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisRealtimeSubscriber implements MessageListener {

    private final RedisMessageListenerContainer listenerContainer;
    private final RealtimeSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    @PostConstruct
    public void init() {
        listenerContainer.addMessageListener(this, new ChannelTopic(RedisRealtimePublisher.REALTIME_CHANNEL));
        log.info("Subscribed to Redis realtime channel: {}", RedisRealtimePublisher.REALTIME_CHANNEL);
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String json = new String(message.getBody(), StandardCharsets.UTF_8);
            RealtimeEvent event = objectMapper.readValue(json, RealtimeEvent.class);
            Long targetUserId = event.getTargetUserId();

            if (targetUserId == null) {
                return;
            }

            List<WebSocketSession> sessions = sessionRegistry.getSessions(targetUserId);
            if (sessions.isEmpty()) {
                return;
            }

            // Exclude internal targetUserId from the payload sent to client
            event.setTargetUserId(null);
            String clientPayload = objectMapper.writeValueAsString(event);
            TextMessage textMessage = new TextMessage(clientPayload);

            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    try {
                        synchronized (session) {
                            session.sendMessage(textMessage);
                        }
                    } catch (IOException e) {
                        log.warn("Failed to deliver realtime event {} to session {}: {}",
                                event.getType(), session.getId(), e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error processing Redis realtime message: {}", e.getMessage(), e);
        }
    }
}

