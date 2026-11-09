package com.example.english_app.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisRealtimePublisher implements RealtimePublisher {

    public static final String REALTIME_CHANNEL = "realtime:events";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void sendToUser(Long userId, String type, Object data) {
        if (userId == null) {
            log.warn("Cannot send realtime event {} to null userId", type);
            return;
        }

        RealtimeEvent event = RealtimeEvent.of(type, userId, data);
        try {
            String json = objectMapper.writeValueAsString(event);
            redisTemplate.convertAndSend(REALTIME_CHANNEL, json);
            log.debug("Published realtime event {} for user {} to Redis channel", type, userId);
        } catch (Exception e) {
            log.error("Failed to publish realtime event {} for user {}: {}", type, userId, e.getMessage(), e);
        }
    }
}

