package com.example.english_app.service.auth;

import com.example.english_app.config.PasswordResetProperties;
import com.example.english_app.dto.response.VerifyResetOtpResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.auth.OtpService.Purpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetServiceTest {

    private static final String EMAIL = "student@example.com";

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailService emailService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> values;
    @Mock private OtpService otpService;

    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepository, passwordEncoder, emailService, redisTemplate, otpService,
                new PasswordResetProperties());
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(otpService.ttl()).thenReturn(Duration.ofMinutes(10));
    }

    @Test
    void forgotPasswordEmailsACodeToALocalAccount() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(student(AuthProvider.LOCAL)));
        when(otpService.issue(Purpose.PASSWORD_RESET, EMAIL, Map.of("userId", "10"))).thenReturn("042917");

        service.forgotPassword(" Student@Example.com ");

        verify(otpService).checkSendLimits(Purpose.PASSWORD_RESET, EMAIL);
        verify(emailService).sendResetPasswordOtpEmail(EMAIL, "042917", 10L);
    }

    @Test
    void googleRecoveryUsesAccountBoundEmailProof() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(student(AuthProvider.GOOGLE)));
        when(otpService.issue(Purpose.PASSWORD_RESET, EMAIL, Map.of("userId", "10"))).thenReturn("042917");
        service.forgotPassword(EMAIL);
        verify(emailService).sendResetPasswordOtpEmail(EMAIL, "042917", 10L);
    }

    @Test
    void unknownEmailDoesNotGetACode() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        service.forgotPassword("nobody@example.com");

        // The limits still apply, so the answer (and timing of a refusal) is the same for every email.
        verify(otpService).checkSendLimits(Purpose.PASSWORD_RESET, "nobody@example.com");
        verify(otpService, never()).issue(any(), any(), any());
        verify(emailService, never()).sendResetPasswordOtpEmail(any(), any(), anyLong());
    }

    @Test
    void aRightCodeIsSwappedForAResetToken() {
        when(otpService.verify(Purpose.PASSWORD_RESET, EMAIL, "123456")).thenReturn(Map.of("userId", "10"));
        VerifyResetOtpResponse response = service.verifyOtp("Student@Example.com", "123456");

        verify(otpService).verify(Purpose.PASSWORD_RESET, EMAIL, "123456");
        assertThat(response.resetToken()).isNotBlank();
        assertThat(response.expiresInSeconds()).isEqualTo(600);
        verify(values).set(PasswordResetService.TOKEN_KEY + response.resetToken(), "10:" + EMAIL, Duration.ofMinutes(10));
    }

    @Test
    void aWrongCodeGivesNoToken() {
        when(otpService.verify(Purpose.PASSWORD_RESET, EMAIL, "000000"))
                .thenThrow(ErrorCode.INVALID_OTP.toException());

        assertThatThrownBy(() -> service.verifyOtp(EMAIL, "000000")).isInstanceOf(AppException.class);
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void resettingThePasswordRevokesOldTokens() {
        User user = student(AuthProvider.LOCAL);
        when(values.getAndDelete("reset_password:tok")).thenReturn("10:" + EMAIL);
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-new");

        service.resetPassword("tok", "New@1234");

        assertThat(user.getPassword()).isEqualTo("encoded-new");
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(values).getAndDelete("reset_password:tok");
    }

    @Test
    void recoveryPreservesTheBoundGoogleSubjectAndRevokesSessions() {
        User google = student(AuthProvider.GOOGLE);
        google.setProviderId("original-subject");
        when(values.getAndDelete("reset_password:tok")).thenReturn("10:" + EMAIL, (String) null);
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(google));
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-new");
        service.resetPassword("tok", "New@1234");
        assertThat(google.getProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(google.getProviderId()).isEqualTo("original-subject");
        assertThat(google.getPassword()).isEqualTo("encoded-new");
        assertThat(google.getTokenVersion()).isEqualTo(1);
        assertThatThrownBy(() -> service.resetPassword("tok", "again")).isInstanceOf(AppException.class);
        verify(userRepository).save(google);
    }

    @Test
    void aChangedEmailCannotUseAnOldReset() {
        when(values.getAndDelete("reset_password:tok")).thenReturn("10:previous@example.com");
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(student(AuthProvider.LOCAL)));
        assertThatThrownBy(() -> service.resetPassword("tok", "New@1234")).isInstanceOf(AppException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void anUnknownResetTokenIsRefused() {
        assertThatThrownBy(() -> service.resetPassword("nope", "New@1234"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESET_LINK));
        verify(passwordEncoder, never()).encode(eq("New@1234"));
    }

    private User student(AuthProvider provider) {
        return User.builder()
                .id(10L)
                .email(EMAIL)
                .password("encoded")
                .fullName("Student")
                .role(Role.STUDENT)
                .provider(provider)
                .isActive(true)
                .build();
    }
}
