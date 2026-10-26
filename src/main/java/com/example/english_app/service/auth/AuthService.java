package com.example.english_app.service.auth;

import com.example.english_app.dto.request.ChangePasswordRequest;
import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.request.OAuth2ExchangeRequest;
import com.example.english_app.dto.request.RegisterRequest;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.security.oauth2.OAuth2ExchangeCodeService;
import com.example.english_app.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthService {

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

    public UserResponse register(RegisterRequest request) {

        if (userRepository.findByEmail(
                request.getEmail().toLowerCase().trim())
                .isPresent()) {
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }

        User user = new User();
        user.setEmail(request.getEmail().toLowerCase().trim());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setFullName(request.getFullName());
        user.setPhone(request.getPhone());
        user.setRole(Role.STUDENT);
        user.setProvider(AuthProvider.LOCAL);
        user.setIsActive(true);
        user.setOnboardingCompleted(false);

        userRepository.save(user);
        notificationService.sendWelcome(user);

        // Sent in the background; a mail failure is only logged and never fails the sign-up.
        emailService.sendWelcomeEmail(user.getEmail(), user.getFullName());

        return toUserResponse(user);
    }

    public AuthResponse login(LoginRequest request) {

        User user = userRepository.findByEmail(request.getEmail().toLowerCase().trim())
                .orElseThrow(() -> ErrorCode.INVALID_CREDENTIALS.toException());

        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            throw ErrorCode.GOOGLE_LOGIN_RESTRICTED.toException();
        }

        if(!user.getIsActive()) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }

        if (!passwordEncoder.matches(
                request.getPassword(), user.getPassword())) {
            throw  ErrorCode.INVALID_CREDENTIALS.toException();
        }

        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);

        storeRefreshToken(user, refreshToken);

        return buildAuthResponse(user, accessToken, refreshToken);
    }

    public AuthResponse exchangeOAuth2Code(OAuth2ExchangeRequest request) {
        Long userId = oAuth2ExchangeCodeService.consume(request.getCode());
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (!user.getIsActive()) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }
        String accessToken = tokenService.generateAccessToken(user);
        String refreshToken = tokenService.generateRefreshToken(user);

        storeRefreshToken(user, refreshToken);

        return buildAuthResponse(user, accessToken, refreshToken);
    }

    /**
     * Same answer whether or not the email has an account (or is a Google account), so the endpoint cannot be used
     * to find out who is registered: only an existing local account gets the email.
     */
    public void forgotPassword(String email) {

        User user = userRepository
                .findByEmail(email.toLowerCase().trim())
                .filter(found -> !AuthProvider.GOOGLE.equals(found.getProvider()))
                .orElse(null);
        if (user == null) {
            return;
        }

        String resetToken = java.util.UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(
                "reset_password:" + resetToken,
                user.getEmail(),
                Duration.ofMinutes(15));

        emailService.sendResetPasswordEmail(
                user.getEmail(), resetToken);
    }

    public void resetPassword(String resetToken,
                              String newPassword) {

        String email = redisTemplate.opsForValue()
                .get("reset_password:" + resetToken);

        if (email == null) {
            throw ErrorCode.INVALID_RESET_LINK.toException();
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        user.setPassword(passwordEncoder.encode(newPassword));
        // Whoever holds an old token (possibly the person the password was reset against) is signed out.
        user.revokeTokens();
        userRepository.save(user);

        redisTemplate.delete("reset_password:" + resetToken);
    }

    /**
     * Revokes every token issued so far, on every device, and returns a new pair for the device that made the change.
     */
    public AuthResponse changePassword(String email,
                                       ChangePasswordRequest request) {

        if (!request.getNewPassword()
                .equals(request.getConfirmPassword())) {
            throw ErrorCode.PASSWORD_MISMATCH.toException();
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (!passwordEncoder.matches(
                request.getOldPassword(), user.getPassword())) {
            throw ErrorCode.INCORRECT_OLD_PASSWORD.toException();
        }

        user.setPassword(
                passwordEncoder.encode(request.getNewPassword()));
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
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        // New tokens are bound to the immutable user id. Accept the old email binding
        // during rollout, but still resolve the account by user id to prevent a deleted
        // user's token from authenticating a newly registered account with the same email.
        String tokenEmail = tokenService.getEmailFromToken(refreshToken);
        if (!userId.toString().equals(tokenBinding)
                && (tokenEmail == null || !tokenEmail.equals(tokenBinding))) {
            throw ErrorCode.TOKEN_REVOKED.toException();
        }

        if (!user.getIsActive()) {
            throw ErrorCode.ACCOUNT_LOCKED.toException();
        }
        // Issued before the last password change.
        if (tokenService.getTokenVersion(refreshToken) != user.getTokenVersion()) {
            redisTemplate.delete("refresh_token:" + refreshToken);
            throw ErrorCode.TOKEN_REVOKED.toException();
        }

        String newAccessToken = tokenService
                .generateAccessToken(user);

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

    private UserResponse toUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .avatarUrl(user.getAvatarUrl())
                .provider(user.getProvider() != null ? user.getProvider().name() : null)
                .isActive(user.getIsActive())
                .createdAt(user.getCreatedAt())
                .build();
    }
}

