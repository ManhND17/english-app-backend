package com.example.english_app.service.auth;

import com.example.english_app.config.PasswordResetProperties;
import com.example.english_app.dto.response.VerifyResetOtpResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.auth.OtpService.Purpose;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Forgot password in three steps, the same on web and mobile:
 * <ol>
 *   <li>{@link #forgotPassword}: a 6-digit code is emailed (OtpService);</li>
 *   <li>{@link #verifyOtp}: a correct code is swapped for a short-lived reset token;</li>
 *   <li>{@link #resetPassword}: the token sets the new password.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    static final String TOKEN_KEY = "reset_password:";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final RedisTemplate<String, String> redisTemplate;
    private final OtpService otpService;
    private final PasswordResetProperties properties;

    /**
     * Same answer whether or not the email has an account (or is a Google account), so the endpoint cannot be used
     * to find out who is registered: the resend limits apply to every email, including requests for a Google account.
     * A new code replaces the previous one.
     */
    public void forgotPassword(String rawEmail) {
        String email = normalize(rawEmail);
        otpService.checkSendLimits(Purpose.PASSWORD_RESET, email);

        User user = userRepository.findByEmail(email)
                .filter(found -> found.getDeletedAt() == null)
                .orElse(null);
        // Simulated accounts carry realistic Gmail addresses: whoever really owns one must not get a code for it.
        if (user == null || userRepository.isDemoSeeded(user.getId())) {
            return;
        }

        // Bind recovery to the account that actually received the email challenge.
        String otp = otpService.issue(Purpose.PASSWORD_RESET, email, Map.of("userId", user.getId().toString()));
        emailService.sendResetPasswordOtpEmail(user.getEmail(), otp, otpService.ttl().toMinutes());
    }

    /** Checks the code and, if right, uses it up and returns the token for {@link #resetPassword}. */
    public VerifyResetOtpResponse verifyOtp(String rawEmail, String otp) {
        String email = normalize(rawEmail);
        String userId = otpService.verify(Purpose.PASSWORD_RESET, email, otp).get("userId");
        if (userId == null) {
            throw ErrorCode.INVALID_OTP.toException();
        }

        String resetToken = UUID.randomUUID().toString();
        Duration ttl = properties.getResetTokenTtl();
        redisTemplate.opsForValue().set(TOKEN_KEY + resetToken, userId + ":" + email, ttl);
        return new VerifyResetOtpResponse(resetToken, ttl.toSeconds());
    }

    @Transactional
    public void resetPassword(String resetToken, String newPassword) {
        String binding = redisTemplate.opsForValue().getAndDelete(TOKEN_KEY + resetToken);
        if (binding == null || !binding.matches("[0-9]+:.+")) {
            throw ErrorCode.INVALID_RESET_LINK.toException();
        }
        String[] parts = binding.split(":", 2);
        User user = userRepository.findByIdForUpdate(Long.valueOf(parts[0]))
                .filter(found -> found.getDeletedAt() == null && parts[1].equals(EmailUtils.normalize(found.getEmail())))
                .filter(found -> !userRepository.isDemoSeeded(found.getId()))
                .orElseThrow(() -> ErrorCode.INVALID_RESET_LINK.toException());

        // OTP proof enables password login on the same row. Keep the existing Google subject.
        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            user.setProvider(AuthProvider.LOCAL);
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        // Whoever holds an old token (possibly the person the password was reset against) is signed out.
        user.revokeTokens();
        userRepository.save(user);
    }

    private static String normalize(String email) {
        return email == null ? "" : EmailUtils.normalize(email);
    }
}
