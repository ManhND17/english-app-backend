package com.example.english_app.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class RealtimeHeartbeat {

    private final RealtimeSessionRegistry sessionRegistry;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelayString = "${realtime.ws.heartbeat-ms:25000}")
    public void sendHeartbeat() {
        Set<Long> userIds = sessionRegistry.getLocalUserIds();
        if (userIds.isEmpty()) {
            return;
        }

        RealtimeEvent pingEvent = RealtimeEvent.of("system.ping", null, Collections.emptyMap());
        String pingPayload;
        try {
            pingPayload = objectMapper.writeValueAsString(pingEvent);
        } catch (Exception e) {
            log.error("Failed to serialize system.ping event: {}", e.getMessage());
            return;
        }

        TextMessage pingMessage = new TextMessage(pingPayload);

        for (Long userId : userIds) {
            sessionRegistry.refreshOnline(userId);
            List<WebSocketSession> sessions = sessionRegistry.getSessions(userId);

            for (WebSocketSession session : sessions) {
                if (session.isOpen()) {
                    try {
                        synchronized (session) {
                            session.sendMessage(pingMessage);
                        }
                    } catch (IOException e) {
                        log.debug("Failed to send ping to session {}: {}", session.getId(), e.getMessage());
                        try {
                            session.close(CloseStatus.SESSION_NOT_RELIABLE);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
    }
}

