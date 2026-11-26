package com.example.english_app.service.integration;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiRateLimiterService {
    // A refund after midnight would otherwise push the new day's counter below zero.
    private static final DefaultRedisScript<Long> DECREMENT_IF_POSITIVE = new DefaultRedisScript<>(
            "if tonumber(redis.call('get', KEYS[1]) or '0') > 0 then return redis.call('decr', KEYS[1]) "
                    + "else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    /** AI requests counted today; refused and refunded ones are not counted. */
    public int usedToday(String userEmail) {
        String value = redisTemplate.opsForValue().get(key(userEmail));
        return value == null ? 0 : Integer.parseInt(value);
    }

    private static String key(String userEmail) {
        return "ai_usage:user:" + userEmail + ":date:" + LocalDate.now();
    }

    public boolean checkAndIncrementUsage(String userEmail, int limit) {
        String key = key(userEmail);

        Long currentUsage = redisTemplate.opsForValue().increment(key);
        if (currentUsage == null) {
            return false;
        }
        if (currentUsage == 1) {
            redisTemplate.expire(key, 24, TimeUnit.HOURS);
        }

        log.info("User {} usage: {}/{} requests today", userEmail, currentUsage, limit);
        if (currentUsage > limit) {
            redisTemplate.opsForValue().decrement(key);
            return false;
        }
        return true;
    }

    /** Gives back a request the server failed to serve. */
    public void refund(String userEmail) {
        try {
            redisTemplate.execute(DECREMENT_IF_POSITIVE, List.of(key(userEmail)));
        } catch (RuntimeException e) {
            log.warn("Could not refund an AI request: {}", e.toString());
        }
    }
}

