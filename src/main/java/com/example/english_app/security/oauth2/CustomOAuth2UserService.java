package com.example.english_app.security.oauth2;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User oAuth2User = super.loadUser(request);
        return processOAuth2User(oAuth2User.getAttributes());
    }

    CustomOAuth2User processOAuth2User(Map<String, Object> attributes) {
        Object emailVerified = attributes.get("email_verified");
        if (!isEmailVerified(emailVerified)) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified", "Email not verified", null));
        }

        String email = EmailUtils.normalize((String) attributes.get("email"));
        if (email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_request", "Email not provided", null));
        }

        String name = (String) attributes.get("name");
        String picture = (String) attributes.get("picture");
        String googleId = (String) attributes.get("sub");

        User user = userRepository.findByEmail(email)
                .orElseGet(() -> {
                    User newUser = new User();
                    newUser.setEmail(email);
                    newUser.setFullName(name);
                    newUser.setAvatarUrl(picture);
                    newUser.setProvider(AuthProvider.GOOGLE);
                    newUser.setProviderId(googleId);
                    newUser.setRole(Role.STUDENT);
                    newUser.setIsActive(true);
                    newUser.setPassword(UUID.randomUUID().toString());
                    User created = userRepository.save(newUser);
                    notificationService.sendWelcome(created);
                    return created;
                });
        return new CustomOAuth2User(user, attributes);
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
