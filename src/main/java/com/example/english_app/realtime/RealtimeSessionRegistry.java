package com.example.english_app.realtime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@RequiredArgsConstructor
@Slf4j
public class RealtimeSessionRegistry {

    private static final String ONLINE_KEY_PREFIX = "realtime:online:";

    private final StringRedisTemplate redisTemplate;

    @Value("${realtime.ws.max-sessions-per-user:5}")
    private int maxSessionsPerUser;

    @Value("${realtime.ws.heartbeat-seconds:25}")
    private int heartbeatSeconds;

    private final Map<Long, List<WebSocketSession>> sessionsByUserId = new ConcurrentHashMap<>();

    public void register(Long userId, WebSocketSession session) {
        sessionsByUserId.compute(userId, (key, list) -> {
            List<WebSocketSession> sessions = list != null ? list : new CopyOnWriteArrayList<>();
            // If exceeding max concurrent sessions, close oldest
            while (sessions.size() >= maxSessionsPerUser && !sessions.isEmpty()) {
                WebSocketSession oldest = sessions.remove(0);
                if (oldest.isOpen()) {
                    try {
                        oldest.close(new CloseStatus(CloseStatus.POLICY_VIOLATION.getCode(), "Too many concurrent connections"));
                    } catch (IOException e) {
                        log.debug("Error closing old session for user {}: {}", userId, e.getMessage());
                    }
                }
            }
            sessions.add(session);
            return sessions;
        });

        refreshOnline(userId);
    }

    public void unregister(Long userId, WebSocketSession session) {
        sessionsByUserId.computeIfPresent(userId, (key, list) -> {
            list.remove(session);
            return list.isEmpty() ? null : list;
        });

        if (!sessionsByUserId.containsKey(userId)) {
            // No local sessions left. Note: other instances might still have sessions,
            // so we let the Redis key expire naturally via TTL rather than deleting immediately.
            log.debug("No local sessions remaining for user {}", userId);
        }
    }

    public List<WebSocketSession> getSessions(Long userId) {
        List<WebSocketSession> list = sessionsByUserId.get(userId);
        return list != null ? Collections.unmodifiableList(list) : Collections.emptyList();
    }

    public Set<Long> getLocalUserIds() {
        return Collections.unmodifiableSet(sessionsByUserId.keySet());
    }

    public void refreshOnline(Long userId) {
        try {
            // TTL is set to 2 heartbeat periods
            long ttlSeconds = Math.max(50, heartbeatSeconds * 2L);
            redisTemplate.opsForValue().set(ONLINE_KEY_PREFIX + userId, "1", Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            log.warn("Failed to update online presence for user {}: {}", userId, e.getMessage());
        }
    }

    public boolean isOnline(Long userId) {
        if (userId == null) return false;
        // Check local sessions first
        List<WebSocketSession> local = sessionsByUserId.get(userId);
        if (local != null && !local.isEmpty()) {
            return true;
        }
        // Check cluster-wide via Redis
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(ONLINE_KEY_PREFIX + userId));
        } catch (Exception e) {
            log.warn("Failed to check online presence for user {}: {}", userId, e.getMessage());
            return false;
        }
    }
}

