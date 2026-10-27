package com.example.english_app.service.auth;

import com.example.english_app.config.PasswordResetProperties;
import com.example.english_app.dto.response.VerifyResetOtpResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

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
    private static final String OTP_KEY = PasswordResetService.OTP_KEY + EMAIL;

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailService emailService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> values;
    @Mock private HashOperations<String, Object, Object> hashes;

    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepository, passwordEncoder, emailService, redisTemplate,
                new PasswordResetProperties());
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(redisTemplate.<Object, Object>opsForHash()).thenReturn(hashes);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(values.increment(anyString())).thenReturn(1L);
    }

    @Test
    void forgotPasswordEmailsASixDigitCodeAndKeepsOnlyItsHash() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(student(AuthProvider.LOCAL)));

        service.forgotPassword(" Student@Example.com ");

        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendResetPasswordOtpEmail(eq(EMAIL), otp.capture(), eq(10L));
        assertThat(otp.getValue()).matches("\\d{6}");
        verify(hashes).putAll(OTP_KEY, Map.of(
                PasswordResetService.FIELD_HASH, PasswordResetService.hash(EMAIL, otp.getValue()),
                PasswordResetService.FIELD_ATTEMPTS, "0"));
        verify(redisTemplate).expire(OTP_KEY, Duration.ofMinutes(10));
    }

    @Test
    void forgotPasswordAnswersTheSameForUnknownAndGoogleEmails() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(student(AuthProvider.GOOGLE)));

        service.forgotPassword("nobody@example.com");
        service.forgotPassword(EMAIL);

        verify(emailService, never()).sendResetPasswordOtpEmail(any(), any(), anyLong());
        verify(hashes, never()).putAll(any(), any());
    }

    @Test
    void aSecondCodeWithinTheCooldownIsRefused() {
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire(PasswordResetService.COOLDOWN_KEY + EMAIL, TimeUnit.SECONDS)).thenReturn(42L);

        assertThatThrownBy(() -> service.forgotPassword(EMAIL))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_RESEND_TOO_SOON);
                    assertThat(e.getData()).isEqualTo(Map.of("retryAfterSeconds", 42L));
                });
        verify(emailService, never()).sendResetPasswordOtpEmail(any(), any(), anyLong());
    }

    @Test
    void moreThanFiveCodesAnHourAreRefused() {
        when(values.increment(PasswordResetService.SENDS_KEY + EMAIL)).thenReturn(6L);

        assertThatThrownBy(() -> service.forgotPassword(EMAIL))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_SEND_LIMIT_REACHED));
    }

    @Test
    void theRightCodeIsUsedUpAndSwappedForAResetToken() {
        storedCode("123456", 1L);
        when(redisTemplate.delete(OTP_KEY)).thenReturn(true);

        VerifyResetOtpResponse response = service.verifyOtp("Student@Example.com", "123456");

        assertThat(response.resetToken()).isNotBlank();
        assertThat(response.expiresInSeconds()).isEqualTo(600);
        verify(values).set(PasswordResetService.TOKEN_KEY + response.resetToken(), EMAIL, Duration.ofMinutes(10));
    }

    @Test
    void aWrongCodeSaysHowManyTriesAreLeft() {
        storedCode("123456", 2L);

        assertThatThrownBy(() -> service.verifyOtp(EMAIL, "000000"))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_OTP);
                    assertThat(e.getData()).isEqualTo(Map.of("remainingAttempts", 3L));
                });
        verify(redisTemplate, never()).delete(OTP_KEY);
    }

    @Test
    void theFifthWrongCodeDropsIt() {
        storedCode("123456", 5L);

        assertThatThrownBy(() -> service.verifyOtp(EMAIL, "000000"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_TOO_MANY_ATTEMPTS));
        verify(redisTemplate).delete(OTP_KEY);
    }

    @Test
    void evenTheRightCodeIsRefusedPastTheLimit() {
        storedCode("123456", 6L);

        assertThatThrownBy(() -> service.verifyOtp(EMAIL, "123456"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_TOO_MANY_ATTEMPTS));
        verify(values, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void anExpiredCodeLeavesNoKeyBehind() {
        when(hashes.increment(OTP_KEY, PasswordResetService.FIELD_ATTEMPTS, 1)).thenReturn(1L);
        when(hashes.get(OTP_KEY, PasswordResetService.FIELD_HASH)).thenReturn(null);

        assertThatThrownBy(() -> service.verifyOtp(EMAIL, "123456"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_EXPIRED));
        verify(redisTemplate).delete(OTP_KEY);
    }

    @Test
    void resettingThePasswordRevokesOldTokens() {
        User user = student(AuthProvider.LOCAL);
        when(values.get("reset_password:tok")).thenReturn(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("New@1234")).thenReturn("encoded-new");

        service.resetPassword("tok", "New@1234");

        assertThat(user.getPassword()).isEqualTo("encoded-new");
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(redisTemplate).delete("reset_password:tok");
    }

    @Test
    void resetPasswordRejectsGoogleAccountAndDeletesToken() {
        when(values.get("reset_password:tok")).thenReturn(EMAIL);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(student(AuthProvider.GOOGLE)));

        assertThatThrownBy(() -> service.resetPassword("tok", "New@1234"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.GOOGLE_LOGIN_RESTRICTED));
        verify(redisTemplate).delete("reset_password:tok");
        verify(userRepository, never()).save(any());
    }

    @Test
    void anUnknownResetTokenIsRefused() {
        assertThatThrownBy(() -> service.resetPassword("nope", "New@1234"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESET_LINK));
    }

    private void storedCode(String otp, long attemptsAfterThisOne) {
        when(hashes.increment(OTP_KEY, PasswordResetService.FIELD_ATTEMPTS, 1)).thenReturn(attemptsAfterThisOne);
        when(hashes.get(OTP_KEY, PasswordResetService.FIELD_HASH)).thenReturn(PasswordResetService.hash(EMAIL, otp));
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
