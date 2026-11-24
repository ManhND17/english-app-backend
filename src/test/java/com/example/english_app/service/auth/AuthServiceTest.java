package com.example.english_app.service.auth;

import com.example.english_app.dto.request.ChangePasswordRequest;
import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.request.OAuth2ExchangeRequest;
import com.example.english_app.dto.request.RegisterRequest;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.dto.response.RegisterOtpResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ExchangeCodeService;
import com.example.english_app.service.admin.AdminAuditService;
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
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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
    @Mock private OtpService otpService;
    @Mock private AdminAuditService adminAuditService;

    @InjectMocks private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "accessTokenExpiration", 3600L);
        ReflectionTestUtils.setField(authService, "refreshTokenExpiration", 604800L);
    }

    @Test
    void registeringEmailsACodeAndCreatesNoAccountYet() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail(" Lan@Example.com ");
        request.setFullName(" Lan ");
        request.setPassword("secret123");
        when(userRepository.findByEmail("lan@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(otpService.issue(eq(OtpService.Purpose.REGISTER), eq("lan@example.com"), any())).thenReturn("042917");
        when(otpService.ttl()).thenReturn(Duration.ofMinutes(10));
        when(otpService.resendCooldown()).thenReturn(Duration.ofSeconds(60));

        RegisterOtpResponse response = authService.register(request);

        assertThat(response).isEqualTo(new RegisterOtpResponse("lan@example.com", 600, 60));
        verify(otpService).checkSendLimits(OtpService.Purpose.REGISTER, "lan@example.com");
        verify(otpService).issue(OtpService.Purpose.REGISTER, "lan@example.com",
                Map.of("fullName", "Lan", "phone", "", "passwordHash", "hashed"));
        verify(emailService).sendRegisterOtpEmail("lan@example.com", "042917", 10L);
        verify(userRepository, never()).saveAndFlush(any());
        verify(emailService, never()).sendWelcomeEmail(any(), any());
    }

    @Test
    void registeringWithATakenPhoneSendsNoCode() {
        RegisterRequest request = new RegisterRequest("lan@example.com", "Lan", "secret123", "0912345678");
        when(userRepository.findByEmail("lan@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByPhone("0912345678")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PHONE_ALREADY_EXISTS));
        verify(otpService, never()).issue(any(), any(), any());
    }

    @Test
    void theRightCodeCreatesTheStudentAndSignsThemIn() {
        when(otpService.verify(OtpService.Purpose.REGISTER, "lan@example.com", "042917"))
                .thenReturn(Map.of("fullName", "Lan", "phone", "", "passwordHash", "hashed"));
        when(userRepository.findByEmail("lan@example.com")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any())).thenAnswer(saved -> {
            User user = saved.getArgument(0);
            user.setId(42L);
            return user;
        });
        when(tokenService.generateAccessToken(any())).thenReturn("access");
        when(tokenService.generateRefreshToken(any())).thenReturn("refresh");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AuthResponse response = authService.verifyRegistration(" Lan@Example.com ", "042917");

        verify(userRepository).saveAndFlush(argThat(user -> "lan@example.com".equals(user.getEmail())
                && "hashed".equals(user.getPassword()) && "Lan".equals(user.getFullName())
                && user.getPhone() == null && user.getRole() == Role.STUDENT
                && user.getProvider() == AuthProvider.LOCAL));
        verify(notificationService).sendWelcome(argThat(user -> "lan@example.com".equals(user.getEmail())));
        verify(emailService).sendWelcomeEmail("lan@example.com", "Lan");
        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getRefreshToken()).isEqualTo("refresh");
    }

    @Test
    void anEmailTakenWhileTheCodeWasPendingIsNotRegisteredTwice() {
        when(otpService.verify(OtpService.Purpose.REGISTER, "lan@example.com", "042917"))
                .thenReturn(Map.of("fullName", "Lan", "phone", "", "passwordHash", "hashed"));
        when(userRepository.findByEmail("lan@example.com")).thenReturn(Optional.of(student(AuthProvider.GOOGLE)));

        assertThatThrownBy(() -> authService.verifyRegistration("lan@example.com", "042917"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void resendingWithoutAPendingSignUpFails() {
        when(otpService.isPending(OtpService.Purpose.REGISTER, "lan@example.com")).thenReturn(false);

        assertThatThrownBy(() -> authService.resendRegisterOtp("lan@example.com"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REGISTRATION_EXPIRED));
        verify(emailService, never()).sendRegisterOtpEmail(any(), any(), anyLong());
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
