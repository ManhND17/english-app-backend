package com.example.english_app.service.auth;

import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ClientType;
import com.example.english_app.security.oauth2.OAuth2ExchangeTicket;
import com.example.english_app.security.oauth2.OAuth2ExchangeTicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TokenService tokenService;
    @Mock private EmailService emailService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;
    @Mock private OAuth2ExchangeTicketService ticketService;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "accessTokenExpiration", 3600L);
        ReflectionTestUtils.setField(authService, "refreshTokenExpiration", 604800L);
    }

    @Test
    void exchangesFlutterOneTimeCodeAndStoresRefreshToken() {
        String code = "test-auth-code";
        User user = student(10L, true);
        when(ticketService.consume(code)).thenReturn(
                new OAuth2ExchangeTicket(user.getId(), OAuth2ClientType.FLUTTER, Instant.now()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(tokenService.generateAccessToken(user)).thenReturn("mock-access-token");
        when(tokenService.generateRefreshToken(user)).thenReturn("mock-refresh-token");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.exchangeOAuth2Code(code);

        assertThat(response.getAccessToken()).isEqualTo("mock-access-token");
        assertThat(response.getRefreshToken()).isEqualTo("mock-refresh-token");
        assertThat(response.getEmail()).isEqualTo("student@example.com");
        assertThat(response.getRole()).isEqualTo("STUDENT");
        assertThat(response.getProvider()).isEqualTo("GOOGLE");
        assertThat(response.getLoginClient()).isEqualTo("FLUTTER");
        assertThat(response.getOnboardingCompleted()).isFalse();
        verify(valueOperations).set(
                eq("refresh_token:mock-refresh-token"),
                eq(user.getEmail()),
                any(Duration.class));
    }

    @Test
    void rejectsExpiredOrReplayedOneTimeCode() {
        when(ticketService.consume("expired-code"))
                .thenThrow(ErrorCode.INVALID_OAUTH2_CODE.toException());

        assertThatThrownBy(() -> authService.exchangeOAuth2Code("expired-code"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_OAUTH2_CODE);

        verify(userRepository, never()).findById(any());
    }

    @Test
    void rejectsLockedStudentDuringCodeExchange() {
        User user = student(10L, false);
        when(ticketService.consume("valid-code"))
                .thenReturn(new OAuth2ExchangeTicket(user.getId(), OAuth2ClientType.FLUTTER, Instant.now()));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.exchangeOAuth2Code("valid-code"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ACCOUNT_LOCKED);

        verify(tokenService, never()).generateAccessToken(any());
    }

    @Test
    void allowsProvisionedAdminToUseLocalLogin() {
        User admin = User.builder()
                .id(20L)
                .email("admin@example.com")
                .password("encoded-password")
                .role(Role.ADMIN)
                .provider(AuthProvider.LOCAL)
                .isActive(true)
                .build();
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(tokenService.generateAccessToken(admin)).thenReturn("access");
        when(tokenService.generateRefreshToken(admin)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.login(new LoginRequest("admin@example.com", "password"));

        assertThat(response.getRole()).isEqualTo("ADMIN");
        assertThat(response.getLoginClient()).isEqualTo("LOCAL");
        assertThat(response.getOnboardingCompleted()).isNull();
    }

    @Test
    void returnsPersistedOnboardingSummaryForStudentLogin() {
        User student = User.builder()
                .id(22L)
                .email("completed-student@example.com")
                .password("encoded-password")
                .role(Role.STUDENT)
                .provider(AuthProvider.LOCAL)
                .isActive(true)
                .onboardingCompleted(true)
                .build();
        when(userRepository.findByEmail("completed-student@example.com"))
                .thenReturn(Optional.of(student));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(tokenService.generateAccessToken(student)).thenReturn("access");
        when(tokenService.generateRefreshToken(student)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.login(
                new LoginRequest("completed-student@example.com", "password"));

        assertThat(response.getOnboardingCompleted()).isTrue();
    }

    @Test
    void doesNotAllowGoogleAccountToUsePasswordLogin() {
        User googleAdmin = User.builder()
                .id(21L)
                .email("google-admin@example.com")
                .role(Role.ADMIN)
                .provider(AuthProvider.GOOGLE)
                .isActive(true)
                .build();
        when(userRepository.findByEmail("google-admin@example.com")).thenReturn(Optional.of(googleAdmin));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("google-admin@example.com", "password")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.GOOGLE_LOGIN_RESTRICTED);

        verify(passwordEncoder, never()).matches(any(), any());
    }

    private User student(Long id, boolean active) {
        return User.builder()
                .id(id)
                .email("student@example.com")
                .fullName("Student")
                .role(Role.STUDENT)
                .provider(AuthProvider.GOOGLE)
                .isActive(active)
                .build();
    }
}
