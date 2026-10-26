package com.example.english_app.service.auth;

import com.example.english_app.dto.request.ChangePasswordRequest;
import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.request.OAuth2ExchangeRequest;
import com.example.english_app.dto.request.RegisterRequest;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ExchangeCodeService;
import com.example.english_app.service.notification.NotificationService;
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
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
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
    @Mock private OAuth2ExchangeCodeService exchangeCodeService;
    @Mock private NotificationService notificationService;

    @InjectMocks private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "accessTokenExpiration", 3600L);
        ReflectionTestUtils.setField(authService, "refreshTokenExpiration", 604800L);
    }

    @Test
    void registeringWelcomesTheNewStudent() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail(" Lan@Example.com ");
        request.setFullName("Lan");
        request.setPassword("secret123");
        when(userRepository.findByEmail("lan@example.com")).thenReturn(Optional.empty());

        authService.register(request);

        verify(notificationService).sendWelcome(argThat(user ->
                "lan@example.com".equals(user.getEmail())));
        verify(emailService).sendWelcomeEmail("lan@example.com", "Lan");
    }

    @Test
    void localStudentLoginReturnsPersistedOnboardingSummary() {
        User student = student(AuthProvider.LOCAL);
        student.setOnboardingCompleted(true);
        LoginRequest request = new LoginRequest();
        request.setEmail(student.getEmail());
        request.setPassword("Password1!");

        when(userRepository.findByEmail(student.getEmail())).thenReturn(Optional.of(student));
        when(passwordEncoder.matches(request.getPassword(), student.getPassword())).thenReturn(true);
        when(tokenService.generateAccessToken(student)).thenReturn("access");
        when(tokenService.generateRefreshToken(student)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.login(request);

        assertThat(response.getOnboardingCompleted()).isTrue();
        assertThat(response.getRole()).isEqualTo("STUDENT");
    }

    @Test
    void loginRejectsSoftDeletedAccount() {
        User deleted = student(AuthProvider.LOCAL);
        deleted.setDeletedAt(LocalDateTime.now());
        LoginRequest request = new LoginRequest();
        request.setEmail(deleted.getEmail());
        request.setPassword("Password1!");

        when(userRepository.findByEmail(deleted.getEmail())).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    void localStaffLoginDoesNotExposeOnboardingState() {
        User teacher = student(AuthProvider.LOCAL);
        teacher.setRole(Role.TEACHER);
        LoginRequest request = new LoginRequest();
        request.setEmail(teacher.getEmail());
        request.setPassword("Password1!");

        when(userRepository.findByEmail(teacher.getEmail())).thenReturn(Optional.of(teacher));
        when(passwordEncoder.matches(request.getPassword(), teacher.getPassword())).thenReturn(true);
        when(tokenService.generateAccessToken(teacher)).thenReturn("access");
        when(tokenService.generateRefreshToken(teacher)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.login(request);

        assertThat(response.getOnboardingCompleted()).isNull();
    }

    @Test
    void exchangeOAuth2CodeIssuesTokensForActiveStudent() {
        User student = student(AuthProvider.GOOGLE);
        OAuth2ExchangeRequest request = OAuth2ExchangeRequest.builder().code("one-time-code").build();

        when(exchangeCodeService.consume("one-time-code")).thenReturn(student.getId());
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(tokenService.generateAccessToken(student)).thenReturn("access");
        when(tokenService.generateRefreshToken(student)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.exchangeOAuth2Code(request);

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getOnboardingCompleted()).isFalse();
        verify(valueOperations).set(
                eq("refresh_token:refresh"),
                eq(student.getId().toString()),
                any(Duration.class));
    }

    @Test
    void exchangeOAuth2CodeKeepsOriginalRoleAndOmitsStudentOnboardingForStaff() {
        User teacher = student(AuthProvider.LOCAL);
        teacher.setRole(Role.TEACHER);
        OAuth2ExchangeRequest request = OAuth2ExchangeRequest.builder().code("staff-code").build();

        when(exchangeCodeService.consume("staff-code")).thenReturn(teacher.getId());
        when(userRepository.findById(teacher.getId())).thenReturn(Optional.of(teacher));
        when(tokenService.generateAccessToken(teacher)).thenReturn("access");
        when(tokenService.generateRefreshToken(teacher)).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.exchangeOAuth2Code(request);

        assertThat(response.getRole()).isEqualTo("TEACHER");
        assertThat(response.getOnboardingCompleted()).isNull();
    }

    @Test
    void exchangeOAuth2CodeRejectsLockedStudent() {
        User student = student(AuthProvider.GOOGLE);
        student.setIsActive(false);
        OAuth2ExchangeRequest request = OAuth2ExchangeRequest.builder().code("locked-code").build();

        when(exchangeCodeService.consume("locked-code")).thenReturn(student.getId());
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> authService.exchangeOAuth2Code(request))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getErrorCode())
                        .isEqualTo(ErrorCode.ACCOUNT_LOCKED));
    }

    @Test
    void refreshTokenResolvesImmutableUserIdInsteadOfReusedEmail() {
        User deletedUser = student(AuthProvider.LOCAL);
        deletedUser.setEmail("deleted+old@deleted.invalid");
        deletedUser.setIsActive(false);

        when(tokenService.isTokenValid("old-refresh")).thenReturn(true);
        when(tokenService.isRefreshToken("old-refresh")).thenReturn(true);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:old-refresh"))
                .thenReturn("student@example.com");
        when(tokenService.getUserId("old-refresh")).thenReturn(deletedUser.getId());
        when(userRepository.findById(deletedUser.getId())).thenReturn(Optional.of(deletedUser));
        when(tokenService.getEmailFromToken("old-refresh")).thenReturn("student@example.com");

        assertThatThrownBy(() -> authService.refreshToken("old-refresh"))
                .isInstanceOf(AppException.class)
                .satisfies(error -> assertThat(((AppException) error).getErrorCode())
                        .isEqualTo(ErrorCode.ACCOUNT_LOCKED));

        verify(userRepository, never()).findByEmail("student@example.com");
    }

    @Test
    void refreshTokenIssuedBeforeAPasswordChangeIsRevoked() {
        User user = student(AuthProvider.LOCAL);
        user.revokeTokens();
        when(tokenService.isTokenValid("old-refresh")).thenReturn(true);
        when(tokenService.isRefreshToken("old-refresh")).thenReturn(true);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:old-refresh")).thenReturn("10");
        when(tokenService.getUserId("old-refresh")).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(tokenService.getEmailFromToken("old-refresh")).thenReturn("student@example.com");
        when(tokenService.getTokenVersion("old-refresh")).thenReturn(0);

        assertThatThrownBy(() -> authService.refreshToken("old-refresh"))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.TOKEN_REVOKED));
        verify(redisTemplate).delete("refresh_token:old-refresh");
    }

    @Test
    void changingThePasswordRevokesOldTokensAndReturnsANewPair() {
        User user = student(AuthProvider.LOCAL);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Old@1234", "encoded")).thenReturn(true);
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-new");
        when(tokenService.generateAccessToken(user)).thenReturn("new-access");
        when(tokenService.generateRefreshToken(user)).thenReturn("new-refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.changePassword("student@example.com",
                new ChangePasswordRequest("Old@1234", "New@1234", "New@1234"));

        assertThat(user.getTokenVersion()).isEqualTo(1);
        assertThat(user.getPassword()).isEqualTo("encoded-new");
        assertThat(response.getAccessToken()).isEqualTo("new-access");
        assertThat(response.getRefreshToken()).isEqualTo("new-refresh");
        verify(valueOperations).set(eq("refresh_token:new-refresh"), eq("10"), any(Duration.class));
    }

    @Test
    void changePasswordRejectsGoogleAccount() {
        User google = student(AuthProvider.GOOGLE);
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(google));

        assertThatThrownBy(() -> authService.changePassword("student@example.com",
                new ChangePasswordRequest("Old@1234", "New@1234", "New@1234")))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.GOOGLE_LOGIN_RESTRICTED);

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void forgotPasswordAnswersTheSameForUnknownAndGoogleEmails() {
        User google = student(AuthProvider.GOOGLE);
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(google));

        authService.forgotPassword("nobody@example.com");
        authService.forgotPassword("Student@Example.com");

        verify(emailService, never()).sendResetPasswordEmail(any(), any());
    }

    @Test
    void resettingThePasswordRevokesOldTokens() {
        User user = student(AuthProvider.LOCAL);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("reset_password:link")).thenReturn("student@example.com");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-new");

        authService.resetPassword("link", "New@1234");

        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(redisTemplate).delete("reset_password:link");
    }

    @Test
    void resetPasswordRejectsGoogleAccountAndDeletesToken() {
        User google = student(AuthProvider.GOOGLE);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("reset_password:link")).thenReturn("student@example.com");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(google));

        assertThatThrownBy(() -> authService.resetPassword("link", "New@1234"))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.GOOGLE_LOGIN_RESTRICTED);

        verify(redisTemplate).delete("reset_password:link");
        verify(userRepository, never()).saveAndFlush(any());
    }

    private User student(AuthProvider provider) {
        return User.builder()
                .id(10L)
                .email("student@example.com")
                .password("encoded")
                .fullName("Student")
                .role(Role.STUDENT)
                .provider(provider)
                .isActive(true)
                .onboardingCompleted(false)
                .build();
    }
}
