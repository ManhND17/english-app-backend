package com.example.english_app.security.oauth2;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User oAuth2User = super.loadUser(request);
        return processOAuth2User(oAuth2User.getAttributes());
    }

    @Transactional
    CustomOAuth2User processOAuth2User(Map<String, Object> attributes) {
        if (!isEmailVerified(attributes.get("email_verified"))) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified", "Email not verified", null));
        }

        String rawEmail = attributes.get("email") instanceof String s ? s : null;
        String email = EmailUtils.normalize(rawEmail);
        if (email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_request", "Email not provided", null));
        }

        String googleId = attributes.get("sub") instanceof String s ? s.trim() : null;
        if (googleId == null || googleId.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_request", "Subject not provided", null));
        }

        String name = resolveFullName(attributes.get("name"), email);
        String picture = attributes.get("picture") instanceof String s && !s.isBlank() ? s.trim() : null;

        User user = userRepository.findByEmail(email)
                .map(existing -> reconcileExistingAccount(existing, googleId, picture))
                .orElseGet(() -> createGoogleStudent(email, name, picture, googleId));

        return new CustomOAuth2User(user, attributes);
    }

    private User reconcileExistingAccount(User existing, String googleId, String picture) {
        if (existing.getDeletedAt() != null) {
            throw new OAuth2AuthenticationException(new OAuth2Error("account_deleted", "Account deleted", null));
        }

        if (AuthProvider.GOOGLE.equals(existing.getProvider())) {
            if (existing.getProviderId() != null
                    && !existing.getProviderId().isBlank()
                    && !googleId.equals(existing.getProviderId())) {
                throw new OAuth2AuthenticationException(new OAuth2Error("provider_mismatch", "Google subject mismatch", null));
            }
            if (existing.getProviderId() == null || existing.getProviderId().isBlank()) {
                existing.setProviderId(googleId);
                return userRepository.save(existing);
            }
            return existing;
        }

        // Convert unverified LOCAL account to GOOGLE and invalidate prior credentials/tokens to block pre-account takeover
        existing.setProvider(AuthProvider.GOOGLE);
        existing.setProviderId(googleId);
        existing.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        if ((existing.getAvatarUrl() == null || existing.getAvatarUrl().isBlank()) && picture != null) {
            existing.setAvatarUrl(picture);
        }
        existing.revokeTokens();
        return userRepository.save(existing);
    }

    private User createGoogleStudent(String email, String name, String picture, String googleId) {
        User newUser = new User();
        newUser.setEmail(email);
        newUser.setFullName(name);
        newUser.setAvatarUrl(picture);
        newUser.setProvider(AuthProvider.GOOGLE);
        newUser.setProviderId(googleId);
        newUser.setRole(Role.STUDENT);
        newUser.setIsActive(true);
        newUser.setOnboardingCompleted(false);
        newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        User created = userRepository.save(newUser);
        notificationService.sendWelcome(created);
        return created;
    }

    private String resolveFullName(Object rawName, String email) {
        if (rawName instanceof String str && !str.isBlank()) {
            String trimmed = str.trim();
            return trimmed.length() > 150 ? trimmed.substring(0, 150) : trimmed;
        }
        int atIndex = email.indexOf('@');
        String fallback = atIndex > 0 ? email.substring(0, atIndex) : email;
        return fallback.length() > 150 ? fallback.substring(0, 150) : fallback;
    }

    private boolean isEmailVerified(Object emailVerified) {
        if (emailVerified instanceof Boolean bool) {
            return bool;
        }
        if (emailVerified instanceof String str) {
            return Boolean.parseBoolean(str);
        }
        return false;
    }
}
