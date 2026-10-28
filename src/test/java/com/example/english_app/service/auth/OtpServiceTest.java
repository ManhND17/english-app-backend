package com.example.english_app.service.auth;

import com.example.english_app.config.OtpProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.auth.OtpService.Purpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OtpServiceTest {

    private static final String EMAIL = "student@example.com";
    private static final String KEY = "register_otp:" + EMAIL;

    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> values;
    @Mock private HashOperations<String, Object, Object> hashes;

    private OtpService service;

    @BeforeEach
    void setUp() {
        service = new OtpService(redisTemplate, new OtpProperties());
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(redisTemplate.<Object, Object>opsForHash()).thenReturn(hashes);
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(values.increment(anyString())).thenReturn(1L);
    }

    @Test
    void issuingKeepsOnlyTheHashNextToTheData() {
        String code = service.issue(Purpose.REGISTER, EMAIL, Map.of("fullName", "Lan"));

        assertThat(code).matches("\\d{6}");
        verify(redisTemplate).delete(KEY);
        verify(hashes).putAll(KEY, Map.of(
                "fullName", "Lan",
                OtpService.FIELD_HASH, OtpService.hash(EMAIL, code),
                OtpService.FIELD_ATTEMPTS, "0"));
        verify(redisTemplate).expire(KEY, Duration.ofMinutes(10));
    }

    @Test
    void eachPurposeHasItsOwnKeys() {
        assertThat(OtpService.key(Purpose.PASSWORD_RESET, EMAIL)).isEqualTo("reset_otp:" + EMAIL);
        assertThat(OtpService.key(Purpose.REGISTER, EMAIL)).isEqualTo(KEY);
    }

    @Test
    void aSecondCodeWithinTheCooldownIsRefused() {
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        when(redisTemplate.getExpire("register_otp_cooldown:" + EMAIL, TimeUnit.SECONDS)).thenReturn(42L);

        assertThatThrownBy(() -> service.checkSendLimits(Purpose.REGISTER, EMAIL))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_RESEND_TOO_SOON);
                    assertThat(e.getData()).isEqualTo(Map.of("retryAfterSeconds", 42L));
                });
    }

    @Test
    void moreThanFiveCodesAnHourAreRefused() {
        when(values.increment("register_otp_sends:" + EMAIL)).thenReturn(6L);

        assertThatThrownBy(() -> service.checkSendLimits(Purpose.REGISTER, EMAIL))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_SEND_LIMIT_REACHED));
    }

    @Test
    void theRightCodeIsUsedUpAndReturnsItsData() {
        stored("123456", 1L, Map.of("fullName", "Lan"));
        when(redisTemplate.delete(KEY)).thenReturn(true);

        Map<String, String> data = service.verify(Purpose.REGISTER, EMAIL, "123456");

        assertThat(data).isEqualTo(Map.of("fullName", "Lan"));
    }

    @Test
    void aWrongCodeSaysHowManyTriesAreLeft() {
        stored("123456", 2L, Map.of());

        assertThatThrownBy(() -> service.verify(Purpose.REGISTER, EMAIL, "000000"))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_OTP);
                    assertThat(e.getData()).isEqualTo(Map.of("remainingAttempts", 3L));
                });
        verify(redisTemplate, never()).delete(KEY);
    }

    @Test
    void theFifthWrongCodeDropsIt() {
        stored("123456", 5L, Map.of());

        assertThatThrownBy(() -> service.verify(Purpose.REGISTER, EMAIL, "000000"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_TOO_MANY_ATTEMPTS));
        verify(redisTemplate).delete(KEY);
    }

    @Test
    void evenTheRightCodeIsRefusedPastTheLimit() {
        stored("123456", 6L, Map.of());

        assertThatThrownBy(() -> service.verify(Purpose.REGISTER, EMAIL, "123456"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_TOO_MANY_ATTEMPTS));
    }

    @Test
    void anExpiredCodeLeavesNoKeyBehind() {
        when(hashes.increment(KEY, OtpService.FIELD_ATTEMPTS, 1)).thenReturn(1L);
        when(hashes.get(KEY, OtpService.FIELD_HASH)).thenReturn(null);

        assertThatThrownBy(() -> service.verify(Purpose.REGISTER, EMAIL, "123456"))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.OTP_EXPIRED));
        verify(redisTemplate).delete(KEY);
    }

    @Test
    void reissuingKeepsTheDataWithANewCode() {
        Map<Object, Object> current = new HashMap<>(Map.of(
                "fullName", "Lan", OtpService.FIELD_HASH, "old", OtpService.FIELD_ATTEMPTS, "3"));
        when(hashes.entries(KEY)).thenReturn(current);

        String code = service.reissue(Purpose.REGISTER, EMAIL, ErrorCode.REGISTRATION_EXPIRED);

        verify(hashes).putAll(KEY, Map.of(
                "fullName", "Lan",
                OtpService.FIELD_HASH, OtpService.hash(EMAIL, code),
                OtpService.FIELD_ATTEMPTS, "0"));
    }

    @Test
    void reissuingWithNothingWaitingFails() {
        when(hashes.entries(KEY)).thenReturn(Map.of());

        assertThatThrownBy(() -> service.reissue(Purpose.REGISTER, EMAIL, ErrorCode.REGISTRATION_EXPIRED))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REGISTRATION_EXPIRED));
    }

    private void stored(String code, long attemptsAfterThisOne, Map<String, String> data) {
        when(hashes.increment(KEY, OtpService.FIELD_ATTEMPTS, 1)).thenReturn(attemptsAfterThisOne);
        when(hashes.get(KEY, OtpService.FIELD_HASH)).thenReturn(OtpService.hash(EMAIL, code));
        Map<Object, Object> entry = new HashMap<>(data);
        entry.put(OtpService.FIELD_HASH, OtpService.hash(EMAIL, code));
        entry.put(OtpService.FIELD_ATTEMPTS, String.valueOf(attemptsAfterThisOne));
        when(hashes.entries(KEY)).thenReturn(entry);
    }
}
