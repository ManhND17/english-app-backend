package com.example.english_app.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@RequiredArgsConstructor
@Slf4j
public class RealtimeWebSocketHandler extends TextWebSocketHandler {

    private final RealtimeSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = getUserId(session);
        if (userId != null) {
            sessionRegistry.register(userId, session);
            log.info("WebSocket connected for user {}, session {}", userId, session.getId());
        } else {
            log.warn("WebSocket session {} has no userId attribute, closing", session.getId());
            try {
                session.close(CloseStatus.NOT_ACCEPTABLE);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Long userId = getUserId(session);
        if (userId == null) {
            return;
        }

        try {
            JsonNode node = objectMapper.readTree(message.getPayload());
            if (node.hasNonNull("type") && "pong".equalsIgnoreCase(node.get("type").asText())) {
                sessionRegistry.refreshOnline(userId);
                log.debug("Received pong from user {}, session {}", userId, session.getId());
            }
        } catch (Exception e) {
            log.debug("Ignoring unrecognized WebSocket frame from user {}: {}", userId, message.getPayload());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = getUserId(session);
        if (userId != null) {
            sessionRegistry.unregister(userId, session);
            log.info("WebSocket disconnected for user {}, session {}, status {}", userId, session.getId(), status);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Long userId = getUserId(session);
        log.warn("WebSocket transport error for user {}, session {}: {}", userId, session.getId(), exception.getMessage());
        if (userId != null) {
            sessionRegistry.unregister(userId, session);
        }
    }

    private Long getUserId(WebSocketSession session) {
        Object attr = session.getAttributes().get("userId");
        if (attr instanceof Long id) {
            return id;
        }
        if (attr instanceof Number num) {
            return num.longValue();
        }
        return null;
    }
}

