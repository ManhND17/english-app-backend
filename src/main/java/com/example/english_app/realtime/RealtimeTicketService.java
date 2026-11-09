package com.example.english_app.realtime;

import com.example.english_app.dto.chat.RealtimeTicketResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RealtimeTicketService {

    private static final String TICKET_PREFIX = "realtime:ticket:";

    private final StringRedisTemplate redisTemplate;

    @Value("${realtime.ws.ticket-ttl-seconds:30}")
    private int ticketTtlSeconds;

    public RealtimeTicketResponse createTicket(Long userId) {
        String ticket = UUID.randomUUID().toString().replace("-", "");
        String key = TICKET_PREFIX + ticket;
        redisTemplate.opsForValue().set(key, String.valueOf(userId), Duration.ofSeconds(ticketTtlSeconds));
        return RealtimeTicketResponse.builder()
                .ticket(ticket)
                .expiresIn(ticketTtlSeconds)
                .build();
    }

    public Optional<Long> consumeTicket(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return Optional.empty();
        }
        String key = TICKET_PREFIX + ticket.trim();
        String userIdStr;
        try {
            userIdStr = redisTemplate.opsForValue().getAndDelete(key);
        } catch (Exception e) {
            // Fallback if Redis server doesn't support GETDEL command
            userIdStr = redisTemplate.opsForValue().get(key);
            if (userIdStr != null) {
                redisTemplate.delete(key);
            }
        }
        if (userIdStr == null || userIdStr.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(userIdStr.trim()));
        } catch (NumberFormatException e) {
            log.warn("Invalid userId stored for realtime ticket {}: {}", ticket, userIdStr);
            return Optional.empty();
        }
    }
}

