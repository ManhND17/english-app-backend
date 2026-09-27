package com.example.english_app.service.auth;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ClientType;
import com.example.english_app.security.oauth2.OAuth2ExchangeTicket;
import com.example.english_app.security.oauth2.OAuth2ExchangeTicketService;
import com.example.english_app.service.onboarding.OnboardingLifecycleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceOAuth2Test {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TokenService tokenService;
    @Mock private EmailService emailService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private OnboardingLifecycleService onboardingLifecycleService;
    @Mock private OAuth2ExchangeTicketService ticketService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                tokenService,
                emailService,
                redisTemplate,
                onboardingLifecycleService,
                ticketService);
    }

    @Test
    void rechecksStudentRoleAtExchangeTime() {
        OAuth2ExchangeTicket ticket = new OAuth2ExchangeTicket(
                10L, OAuth2ClientType.FLUTTER, Instant.now());
        User staffUser = User.builder()
                .id(10L)
                .email("admin@example.com")
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(ticketService.consume("code")).thenReturn(ticket);
        when(userRepository.findById(10L)).thenReturn(Optional.of(staffUser));

        assertThatThrownBy(() -> authService.exchangeOAuth2Code("code"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ACCESS_DENIED);
        verify(tokenService, never()).generateAccessToken(staffUser);
    }
}
