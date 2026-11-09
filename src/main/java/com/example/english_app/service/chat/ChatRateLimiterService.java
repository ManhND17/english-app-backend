package com.example.english_app.service.chat;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatRateLimiterService {

    private final StringRedisTemplate redisTemplate;

    @Value("${chat.rate-limit.per-minute:20}")
    private int perMinuteLimit;

    public boolean tryAcquire(Long senderId) {
        if (senderId == null) {
            return false;
        }

        long minuteEpoch = System.currentTimeMillis() / 60000;
        String key = "chat:rate-limit:user:" + senderId + ":min:" + minuteEpoch;

        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count == null) {
                return true;
            }
            if (count == 1) {
                redisTemplate.expire(key, 120, TimeUnit.SECONDS);
            }
            if (count > perMinuteLimit) {
                log.warn("Chat rate limit exceeded for user {}: {}/{} in minute {}",
                        senderId, count, perMinuteLimit, minuteEpoch);
                return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("Redis error during chat rate limit check for user {}: {}", senderId, e.getMessage());
            // Fail open if Redis has temporary issues
            return true;
        }
    }
}

