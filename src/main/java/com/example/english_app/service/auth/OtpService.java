package com.example.english_app.service.auth;

import com.example.english_app.config.OtpProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Emailed 6-digit codes, kept in Redis as one hash per purpose and email: the code's hash, the attempts so far and
 * any data that waits for the code (a pending sign-up). The code itself is never stored.
 * Guessing is bounded by the attempts per code; email spam by the resend limits. Limits: {@link OtpProperties}.
 */
@Service
@RequiredArgsConstructor
public class OtpService {

    /** What a code is for; each has its own keys, so a sign-up code never works for a password reset. */
    public enum Purpose {
        PASSWORD_RESET("reset_otp"),
        REGISTER("register_otp");

        final String prefix;

        Purpose(String prefix) {
            this.prefix = prefix;
        }
    }

    static final String FIELD_HASH = "hash";
    static final String FIELD_ATTEMPTS = "attempts";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RedisTemplate<String, String> redisTemplate;
    private final OtpProperties properties;

    public Duration ttl() {
        return properties.getTtl();
    }

    public Duration resendCooldown() {
        return properties.getResendCooldown();
    }

    /**
     * At most one code per cooldown and {@code maxSendsPerHour} per hour for an email; the error data says
     * {@code retryAfterSeconds}. Call before sending any code.
     */
    public void checkSendLimits(Purpose purpose, String email) {
        String cooldownKey = purpose.prefix + "_cooldown:" + email;
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue()
                .setIfAbsent(cooldownKey, "1", properties.getResendCooldown()))) {
            throw ErrorCode.OTP_RESEND_TOO_SOON.toException(retryAfter(cooldownKey, properties.getResendCooldown()));
        }

        String sendsKey = purpose.prefix + "_sends:" + email;
        Long sends = redisTemplate.opsForValue().increment(sendsKey);
        if (sends != null && sends == 1) {
            redisTemplate.expire(sendsKey, Duration.ofHours(1));
        }
        if (sends != null && sends > properties.getMaxSendsPerHour()) {
            throw ErrorCode.OTP_SEND_LIMIT_REACHED.toException(retryAfter(sendsKey, Duration.ofHours(1)));
        }
    }

    /** A new code for the email, replacing any earlier one and its data; {@code data} is returned by {@link #verify}. */
    public String issue(Purpose purpose, String email, Map<String, String> data) {
        String code = newCode();
        Map<String, String> entry = new HashMap<>(data);
        entry.put(FIELD_HASH, hash(email, code));
        entry.put(FIELD_ATTEMPTS, "0");
        String key = key(purpose, email);
        redisTemplate.delete(key);
        redisTemplate.opsForHash().putAll(key, entry);
        redisTemplate.expire(key, properties.getTtl());
        return code;
    }

    /** Whether a code (and its data) is waiting for this email. */
    public boolean isPending(Purpose purpose, String email) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key(purpose, email)));
    }

    /**
     * A new code for an entry that is still waiting, keeping its data and giving it a fresh lifetime and attempts.
     * Throws {@code missing} when nothing is waiting.
     */
    public String reissue(Purpose purpose, String email, ErrorCode missing) {
        String key = key(purpose, email);
        Map<Object, Object> current = redisTemplate.opsForHash().entries(key);
        if (current.isEmpty() || current.get(FIELD_HASH) == null) {
            throw missing.toException();
        }
        Map<String, String> data = new HashMap<>();
        current.forEach((field, value) -> data.put(field.toString(), value.toString()));
        return issue(purpose, email, data);
    }

    /**
     * Checks the code and, if right, uses it up and returns the data stored with it (without the code fields).
     * Every check counts as an attempt (counted before comparing, so parallel guesses cannot go past the limit);
     * the last allowed wrong attempt drops the entry.
     */
    public Map<String, String> verify(Purpose purpose, String email, String code) {
        String key = key(purpose, email);
        HashOperations<String, Object, Object> hash = redisTemplate.opsForHash();

        Long attempts = hash.increment(key, FIELD_ATTEMPTS, 1);
        Object stored = hash.get(key, FIELD_HASH);
        if (stored == null) {
            // Nothing waiting, or it expired between the two calls: the increment must not leave a key without a TTL.
            redisTemplate.delete(key);
            throw ErrorCode.OTP_EXPIRED.toException();
        }

        int max = properties.getMaxAttempts();
        if (attempts != null && attempts > max) {
            redisTemplate.delete(key);
            throw ErrorCode.OTP_TOO_MANY_ATTEMPTS.toException();
        }
        boolean matches = MessageDigest.isEqual(
                stored.toString().getBytes(StandardCharsets.UTF_8),
                hash(email, code).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            long remaining = max - (attempts == null ? max : attempts);
            if (remaining <= 0) {
                redisTemplate.delete(key);
                throw ErrorCode.OTP_TOO_MANY_ATTEMPTS.toException();
            }
            throw new AppException(ErrorCode.INVALID_OTP,
                    "Mã OTP không đúng. Còn " + remaining + " lần thử.", Map.of("remainingAttempts", remaining));
        }

        Map<Object, Object> entry = hash.entries(key);
        // One use only: of two requests with the right code at once, only the one that deletes the key goes on.
        if (!Boolean.TRUE.equals(redisTemplate.delete(key))) {
            throw ErrorCode.OTP_EXPIRED.toException();
        }
        Map<String, String> data = new HashMap<>();
        entry.forEach((field, value) -> data.put(field.toString(), value.toString()));
        data.remove(FIELD_HASH);
        data.remove(FIELD_ATTEMPTS);
        return data;
    }

    static String key(Purpose purpose, String email) {
        return purpose.prefix + ":" + email;
    }

    static String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /** Salted with the email so the same code for two people does not give the same hash. */
    static String hash(String email, String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((email + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    private Map<String, Long> retryAfter(String key, Duration fallback) {
        Long seconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        return Map.of("retryAfterSeconds", seconds == null || seconds < 0 ? fallback.toSeconds() : seconds);
    }
}
