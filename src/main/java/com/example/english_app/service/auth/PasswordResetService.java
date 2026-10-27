package com.example.english_app.service.auth;

import com.example.english_app.config.PasswordResetProperties;
import com.example.english_app.dto.response.VerifyResetOtpResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Forgot password in three steps, the same on web and mobile:
 * <ol>
 *   <li>{@link #forgotPassword}: a 6-digit code is emailed (only its hash is kept in Redis);</li>
 *   <li>{@link #verifyOtp}: a correct code is swapped for a short-lived reset token;</li>
 *   <li>{@link #resetPassword}: the token sets the new password.</li>
 * </ol>
 * Guessing is bounded by the attempt limit per code and the resend limits per email.
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    static final String OTP_KEY = "reset_otp:";
    static final String COOLDOWN_KEY = "reset_otp_cooldown:";
    static final String SENDS_KEY = "reset_otp_sends:";
    static final String TOKEN_KEY = "reset_password:";
    static final String FIELD_HASH = "hash";
    static final String FIELD_ATTEMPTS = "attempts";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final RedisTemplate<String, String> redisTemplate;
    private final PasswordResetProperties properties;

    /**
     * Same answer whether or not the email has an account (or is a Google account), so the endpoint cannot be used
     * to find out who is registered: the resend limits apply to every email, but only a local account gets a code.
     * A new code replaces the previous one.
     */
    public void forgotPassword(String rawEmail) {
        String email = normalize(rawEmail);
        checkSendLimits(email);

        User user = userRepository.findByEmail(email)
                .filter(found -> found.getDeletedAt() == null && !AuthProvider.GOOGLE.equals(found.getProvider()))
                .orElse(null);
        if (user == null) {
            return;
        }

        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));
        String key = OTP_KEY + email;
        redisTemplate.opsForHash().putAll(key, Map.of(FIELD_HASH, hash(email, otp), FIELD_ATTEMPTS, "0"));
        redisTemplate.expire(key, properties.getOtpTtl());

        emailService.sendResetPasswordOtpEmail(user.getEmail(), otp, properties.getOtpTtl().toMinutes());
    }

    /**
     * Checks the code and, if right, uses it up and returns the token for {@link #resetPassword}.
     * Every check counts as an attempt (counted before comparing, so parallel guesses cannot go past the limit).
     */
    public VerifyResetOtpResponse verifyOtp(String rawEmail, String otp) {
        String email = normalize(rawEmail);
        String key = OTP_KEY + email;
        HashOperations<String, Object, Object> hash = redisTemplate.opsForHash();

        Long attempts = hash.increment(key, FIELD_ATTEMPTS, 1);
        Object stored = hash.get(key, FIELD_HASH);
        if (stored == null) {
            // No code, or it expired between the two calls: the increment must not leave a key without a TTL.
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
                hash(email, otp).getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            long remaining = max - (attempts == null ? max : attempts);
            if (remaining <= 0) {
                redisTemplate.delete(key);
                throw ErrorCode.OTP_TOO_MANY_ATTEMPTS.toException();
            }
            throw new AppException(ErrorCode.INVALID_OTP,
                    "Mã OTP không đúng. Còn " + remaining + " lần thử.", Map.of("remainingAttempts", remaining));
        }
        // One use only: of two requests with the right code at once, only the one that deletes the key goes on.
        if (!Boolean.TRUE.equals(redisTemplate.delete(key))) {
            throw ErrorCode.OTP_EXPIRED.toException();
        }

        String resetToken = UUID.randomUUID().toString();
        Duration ttl = properties.getResetTokenTtl();
        redisTemplate.opsForValue().set(TOKEN_KEY + resetToken, email, ttl);
        return new VerifyResetOtpResponse(resetToken, ttl.toSeconds());
    }

    @Transactional
    public void resetPassword(String resetToken, String newPassword) {
        String email = redisTemplate.opsForValue().get(TOKEN_KEY + resetToken);
        if (email == null) {
            throw ErrorCode.INVALID_RESET_LINK.toException();
        }

        User user = userRepository.findByEmail(EmailUtils.normalize(email))
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            redisTemplate.delete(TOKEN_KEY + resetToken);
            throw ErrorCode.GOOGLE_LOGIN_RESTRICTED.toException();
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        // Whoever holds an old token (possibly the person the password was reset against) is signed out.
        user.revokeTokens();
        userRepository.save(user);

        redisTemplate.delete(TOKEN_KEY + resetToken);
    }

    /** At most one code per cooldown and {@code maxSendsPerHour} per hour for an email; data says when to retry. */
    private void checkSendLimits(String email) {
        String cooldownKey = COOLDOWN_KEY + email;
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue()
                .setIfAbsent(cooldownKey, "1", properties.getResendCooldown()))) {
            throw ErrorCode.OTP_RESEND_TOO_SOON.toException(retryAfter(cooldownKey, properties.getResendCooldown()));
        }

        String sendsKey = SENDS_KEY + email;
        Long sends = redisTemplate.opsForValue().increment(sendsKey);
        if (sends != null && sends == 1) {
            redisTemplate.expire(sendsKey, Duration.ofHours(1));
        }
        if (sends != null && sends > properties.getMaxSendsPerHour()) {
            throw ErrorCode.OTP_SEND_LIMIT_REACHED.toException(retryAfter(sendsKey, Duration.ofHours(1)));
        }
    }

    private Map<String, Long> retryAfter(String key, Duration fallback) {
        Long seconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        return Map.of("retryAfterSeconds", seconds == null || seconds < 0 ? fallback.toSeconds() : seconds);
    }

    private static String normalize(String email) {
        return email == null ? "" : EmailUtils.normalize(email);
    }

    /** Salted with the email so the same code for two people does not give the same hash. */
    static String hash(String email, String otp) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((email + ":" + otp).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
