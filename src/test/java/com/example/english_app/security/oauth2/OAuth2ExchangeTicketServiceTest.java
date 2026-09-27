package com.example.english_app.security.oauth2;

import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2ExchangeTicketServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private ObjectMapper objectMapper;
    private OAuth2ClientProperties properties;
    private OAuth2ExchangeTicketService service;

    @Mock
    private OAuth2Metrics metrics;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        properties = new OAuth2ClientProperties();
        properties.setExchangeCodeTtl(Duration.ofMinutes(2));
        service = new OAuth2ExchangeTicketService(redisTemplate, objectMapper, properties, metrics);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    void issueStoresShortLivedTicketWithoutEmail() {
        String code = service.issue(42L, OAuth2ClientType.FLUTTER);

        assertThat(code).isNotBlank();
        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.eq(OAuth2ExchangeTicketService.KEY_PREFIX + code),
                anyString(),
                org.mockito.ArgumentMatchers.eq(Duration.ofMinutes(2)));
    }

    @Test
    void consumeAtomicallyGetsAndDeletesTicket() throws Exception {
        OAuth2ExchangeTicket stored = new OAuth2ExchangeTicket(
                42L, OAuth2ClientType.ADMIN_WEB, Instant.parse("2026-09-27T00:00:00Z"));
        when(valueOperations.getAndDelete(OAuth2ExchangeTicketService.KEY_PREFIX + "once"))
                .thenReturn(objectMapper.writeValueAsString(stored));

        OAuth2ExchangeTicket consumed = service.consume("once");

        assertThat(consumed.userId()).isEqualTo(42L);
        assertThat(consumed.clientType()).isEqualTo(OAuth2ClientType.ADMIN_WEB);
        verify(valueOperations).getAndDelete(OAuth2ExchangeTicketService.KEY_PREFIX + "once");
    }

    @Test
    void consumedOrExpiredTicketCannotBeReplayed() {
        when(valueOperations.getAndDelete(OAuth2ExchangeTicketService.KEY_PREFIX + "replayed"))
                .thenReturn(null);

        assertThatThrownBy(() -> service.consume("replayed"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_TOKEN);
    }
}
