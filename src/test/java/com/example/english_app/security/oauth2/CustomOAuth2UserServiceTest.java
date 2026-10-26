package com.example.english_app.security.oauth2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationService;

@ExtendWith(MockitoExtension.class)
class CustomOAuth2UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;

    @InjectMocks private CustomOAuth2UserService userService;

    @Test
    void unverifiedEmailRejectsAuthenticationAndDoesNotMergeIntoLocalAccount() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-123",
                "email", "localuser@example.com",
                "email_verified", false,
                "name", "Attacker"
        );

        assertThatThrownBy(() -> userService.processOAuth2User(attributes))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("email_not_verified"));

        verify(userRepository, never()).findByEmail(any());
        verify(userRepository, never()).save(any());
        verify(notificationService, never()).sendWelcome(any());
    }

    @Test
    void missingEmailVerifiedAttributeRejectsAuthentication() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-123",
                "email", "localuser@example.com",
                "name", "Attacker"
        );

        assertThatThrownBy(() -> userService.processOAuth2User(attributes))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("email_not_verified"));

        verify(userRepository, never()).findByEmail(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void verifiedEmailMergesIntoExistingLocalAccount() {
        User existingUser = User.builder()
                .id(10L)
                .email("student@example.com")
                .fullName("Local Student")
                .provider(AuthProvider.LOCAL)
                .role(Role.STUDENT)
                .isActive(true)
                .build();

        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(existingUser));

        Map<String, Object> attributes = Map.of(
                "sub", "google-123",
                "email", "  Student@Example.Com  ",
                "email_verified", true,
                "name", "Local Student"
        );

        CustomOAuth2User result = userService.processOAuth2User(attributes);

        assertThat(result.getUser()).isSameAs(existingUser);
        verify(userRepository, never()).save(any());
        verify(notificationService, never()).sendWelcome(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE"})
    void stringEmailVerifiedCreatesNewGoogleStudentAccountWhenNotFound(String verifiedValue) {
        when(userRepository.findByEmail("newbie@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> attributes = Map.of(
                "sub", "google-456",
                "email", "newbie@example.com",
                "email_verified", verifiedValue,
                "name", "New Student",
                "picture", "https://avatar.test/img.png"
        );

        CustomOAuth2User result = userService.processOAuth2User(attributes);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("newbie@example.com");
        assertThat(saved.getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(saved.getProviderId()).isEqualTo("google-456");
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getIsActive()).isTrue();

        verify(notificationService).sendWelcome(saved);
        assertThat(result.getUser()).isSameAs(saved);
    }

    @Test
    void missingOrBlankEmailThrowsException() {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("sub", "google-789");
        attributes.put("email", "   ");
        attributes.put("email_verified", true);

        assertThatThrownBy(() -> userService.processOAuth2User(attributes))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(ex -> assertThat(((OAuth2AuthenticationException) ex).getError().getErrorCode())
                        .isEqualTo("invalid_request"));

        verify(userRepository, never()).findByEmail(any());
    }
}
