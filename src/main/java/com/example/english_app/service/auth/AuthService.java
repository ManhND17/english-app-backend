package com.example.english_app.service.auth;

import com.example.english_app.dto.request.ChangePasswordRequest;
import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.request.OAuth2ExchangeRequest;
import com.example.english_app.dto.request.RegisterRequest;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.dto.response.RegisterOtpResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ExchangeCodeService;
import com.example.english_app.service.admin.AdminAuditService;
import com.example.english_app.service.auth.OtpService.Purpose;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

    /** Sign-up details waiting in Redis with the code (OtpService data fields). */
    private static final String PENDING_FULL_NAME = "fullName";
    private static final String PENDING_PHONE = "phone";
    private static final String PENDING_PASSWORD_HASH = "passwordHash";

    @Value("${jwt.access-token-expiration}")
    private long accessTokenExpiration;

    @Value("${jwt.refresh-token-expiration}")
    private long refreshTokenExpiration;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final EmailService emailService;
    private final RedisTemplate<String, String> redisTemplate;
    private final OAuth2ExchangeCodeService oAuth2ExchangeCodeService;
    private final NotificationService notificationService;
    private final OtpService otpService;
    private final AdminAuditService adminAuditService;

    /**
     * Sign-up, step 1: checks the details and emails a 6-digit code. No account yet: the details (password already
     * hashed) wait in Redis with the code until {@link #verifyRegistration}. Signing up again with the same email
     * replaces them.
     */
    public RegisterOtpResponse register(RegisterRequest request) {
        String email = EmailUtils.normalize(request.getEmail());
        if (userRepository.findByEmail(email).isPresent()) {
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }
        String phone = StringUtils.hasText(request.getPhone()) ? request.getPhone().trim() : "";
        if (!phone.isEmpty() && userRepository.existsByPhone(phone)) {
            throw ErrorCode.PHONE_ALREADY_EXISTS.toException();
        }
        otpService.checkSendLimits(Purpose.REGISTER, email);

        String otp = otpService.issue(Purpose.REGISTER, email, Map.of(
                PENDING_FULL_NAME, request.getFullName().trim(),
                PENDING_PHONE, phone,
                PENDING_PASSWORD_HASH, passwordEncoder.encode(request.getPassword())));
        emailService.sendRegisterOtpEmail(email, otp, otpService.ttl().toMinutes());
        return registerOtpResponse(email);
    }

    /** Sign-up: a new code for a sign-up that is still waiting (details kept, lifetime and attempts restarted). */
    public RegisterOtpResponse resendRegisterOtp(String rawEmail) {
        String email = EmailUtils.normalize(rawEmail);
        if (!otpService.isPending(Purpose.REGISTER, email)) {
            throw ErrorCode.REGISTRATION_EXPIRED.toException();
        }
        otpService.checkSendLimits(Purpose.REGISTER, email);

        String otp = otpService.reissue(Purpose.REGISTER, email, ErrorCode.REGISTRATION_EXPIRED);
        emailService.sendRegisterOtpEmail(email, otp, otpService.ttl().toMinutes());
        return registerOtpResponse(email);
    }

    /**
     * Sign-up, step 2: a right code creates the student account from the waiting details and signs them in.
     * The email is checked again: it may have been taken (e.g. with Google) while the code was on its way.
     */
    public AuthResponse verifyRegistration(String rawEmail, String otp) {
        String email = EmailUtils.normalize(rawEmail);
        Map<String, String> pending = otpService.verify(Purpose.REGISTER, email, otp);
        if (userRepository.findByEmail(email).isPresent()) {
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(pending.get(PENDING_PASSWORD_HASH));
        user.setFullName(pending.get(PENDING_FULL_NAME));
        user.setPhone(StringUtils.hasText(pending.get(PENDING_PHONE)) ? pending.get(PENDING_PHONE) : null);
        user.setRole(Role.STUDENT);
        user.setProvider(AuthProvider.LOCAL);
        user.setIsActive(true);
        user.setOnboardingCompleted(false);

        userRepository.saveAndFlush(user);
        notificationService.sendWelcome(user);
        // Sent asynchronously; saveAndFlush above ensures DB constraints succeed before dispatching mail
        emailService.sendWelcomeEmail(user.getEmail(), user.getFullName());

        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);
        storeRefreshToken(user, refreshToken);
        return buildAuthResponse(user, accessToken, refreshToken);
    }

    private RegisterOtpResponse registerOtpResponse(String email) {
        return new RegisterOtpResponse(email, otpService.ttl().toSeconds(), otpService.resendCooldown().toSeconds());
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(EmailUtils.normalize(request.getEmail()))
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.INVALID_CREDENTIALS.toException());

        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            throw ErrorCode.GOOGLE_LOGIN_RESTRICTED.toException();
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw ErrorCode.INVALID_CREDENTIALS.toException();
        }

        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);

        storeRefreshToken(user, refreshToken);
        recordPortalLogin(user, "Email & mật khẩu");

        return buildAuthResponse(user, accessToken, refreshToken);
    }

    public AuthResponse exchangeOAuth2Code(OAuth2ExchangeRequest request) {
        Long userId = oAuth2ExchangeCodeService.consume(request.getCode());
        User user = userRepository.findById(userId)
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }
        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);

        storeRefreshToken(user, refreshToken);
        recordPortalLogin(user, "Google OAuth2");

        return buildAuthResponse(user, accessToken, refreshToken);
    }

    private void recordPortalLogin(User user, String method) {
        if (user.getRole() == Role.ADMIN) {
            adminAuditService.recordForActor(user.getId(), AdminAuditAction.ADMIN_LOGIN, user.getId(),
                    "Trang quản trị", "Đăng nhập trang quản trị (" + method + ")");
        } else if (user.getRole() == Role.TEACHER) {
            adminAuditService.recordForActor(user.getId(), AdminAuditAction.TEACHER_LOGIN, user.getId(),
                    "Trang giáo viên", "Đăng nhập trang giáo viên (" + method + ")");
        }
    }

    /**
     * Revokes every token issued so far, on every device, and returns a new pair for the device that made the change.
     */
    public AuthResponse changePassword(String email, ChangePasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw ErrorCode.PASSWORD_MISMATCH.toException();
        }

        User user = userRepository.findByEmail(EmailUtils.normalize(email))
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            throw ErrorCode.GOOGLE_LOGIN_RESTRICTED.toException();
        }

        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw ErrorCode.INCORRECT_OLD_PASSWORD.toException();
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.revokeTokens();
        userRepository.save(user);

        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);
        storeRefreshToken(user, refreshToken);
        return buildAuthResponse(user, accessToken, refreshToken);
    }

    public AuthResponse refreshToken(String refreshToken) {
        if (!tokenService.isTokenValid(refreshToken) || !tokenService.isRefreshToken(refreshToken)) {
            throw ErrorCode.INVALID_TOKEN.toException();
        }

        String tokenBinding = redisTemplate.opsForValue().get("refresh_token:" + refreshToken);
        if (tokenBinding == null) {
            throw ErrorCode.TOKEN_REVOKED.toException();
        }

        Long userId = tokenService.getUserId(refreshToken);
        if (userId == null) {
            throw ErrorCode.INVALID_TOKEN.toException();
        }

        User user = userRepository.findById(userId)
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        // Legacy refresh tokens bound email instead of userId in Redis
        String tokenEmail = tokenService.getEmailFromToken(refreshToken);
        if (!userId.toString().equals(tokenBinding)
                && (tokenEmail == null || !tokenEmail.equals(tokenBinding))) {
            throw ErrorCode.TOKEN_REVOKED.toException();
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }
        if (tokenService.getTokenVersion(refreshToken) != user.getTokenVersion()) {
            redisTemplate.delete("refresh_token:" + refreshToken);
            throw ErrorCode.TOKEN_REVOKED.toException();
        }

        String newAccessToken = tokenService.generateAccessToken(user);

        return buildAuthResponse(user, newAccessToken, refreshToken);
    }

    public void logout(String refreshToken) {
        if (!tokenService.isTokenValid(refreshToken)) {
            throw ErrorCode.INVALID_TOKEN.toException();
        }

        redisTemplate.delete("refresh_token:" + refreshToken);
    }

    private void storeRefreshToken(User user, String refreshToken) {
        redisTemplate.opsForValue().set(
                "refresh_token:" + refreshToken,
                user.getId().toString(),
                Duration.ofSeconds(refreshTokenExpiration));
    }

    private AuthResponse buildAuthResponse(User user, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpiration)
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .provider(user.getProvider() != null ? user.getProvider().name() : null)
                .onboardingCompleted(Role.STUDENT.equals(user.getRole())
                        ? Boolean.TRUE.equals(user.getOnboardingCompleted())
                        : null)
                .build();
    }
}
