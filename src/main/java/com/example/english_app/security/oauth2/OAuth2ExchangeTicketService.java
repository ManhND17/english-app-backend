package com.example.english_app.security.oauth2;

import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OAuth2ExchangeTicketService {

    static final String KEY_PREFIX = "oauth2_exchange:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final OAuth2ClientProperties properties;
    private final OAuth2Metrics metrics;

    public String issue(Long userId) {
        String code = UUID.randomUUID().toString();
        OAuth2ExchangeTicket ticket = new OAuth2ExchangeTicket(userId, OAuth2ClientType.FLUTTER, Instant.now());

        try {
            redisTemplate.opsForValue().set(
                    KEY_PREFIX + code,
                    objectMapper.writeValueAsString(ticket),
                    properties.getExchangeCodeTtl());
            metrics.ticketIssued(OAuth2ClientType.FLUTTER);
            return code;
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize OAuth2 exchange ticket", exception);
        }
    }

    public OAuth2ExchangeTicket consume(String code) {
        if (code == null || code.isBlank()) {
            metrics.ticketRejected();
            throw ErrorCode.INVALID_OAUTH2_CODE.toException();
        }

        String serializedTicket = redisTemplate.opsForValue().getAndDelete(KEY_PREFIX + code);
        if (serializedTicket == null) {
            metrics.ticketRejected();
            throw ErrorCode.INVALID_OAUTH2_CODE.toException();
        }

        try {
            OAuth2ExchangeTicket ticket = objectMapper.readValue(serializedTicket, OAuth2ExchangeTicket.class);
            if (ticket.userId() == null || ticket.clientType() == null) {
                metrics.ticketRejected();
                throw ErrorCode.INVALID_OAUTH2_CODE.toException();
            }
            metrics.ticketConsumed(ticket.clientType());
            return ticket;
        } catch (JsonProcessingException exception) {
            metrics.ticketRejected();
            throw ErrorCode.INVALID_OAUTH2_CODE.toException();
        }
    }
}
