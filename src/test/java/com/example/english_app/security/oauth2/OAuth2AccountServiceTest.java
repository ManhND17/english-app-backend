package com.example.english_app.security.oauth2;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuth2AccountServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OAuth2AccountService service;

    @Test
    void flutterCreatesStudentFromVerifiedGoogleProfile() {
        Map<String, Object> attributes = googleProfile("student@example.com", "google-1");
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User user = service.resolve(OAuth2ClientType.FLUTTER, attributes);

        assertThat(user.getRole()).isEqualTo(Role.STUDENT);
        assertThat(user.getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(user.getProviderId()).isEqualTo("google-1");
        assertThat(user.getPassword()).isNull();
    }

    @Test
    void adminLoginNeverAutoProvisionsAccount() {
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.empty());

        assertOauthError(
                () -> service.resolve(OAuth2ClientType.ADMIN_WEB, googleProfile("admin@example.com", "google-2")),
                "admin_account_not_provisioned");
        verify(userRepository, never()).save(any());
    }

    @Test
    void flutterCannotAuthenticateAdminAccount() {
        User admin = User.builder()
                .email("admin@example.com")
                .role(Role.ADMIN)
                .provider(AuthProvider.LOCAL)
                .isActive(true)
                .build();
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));

        assertOauthError(
                () -> service.resolve(OAuth2ClientType.FLUTTER, googleProfile("admin@example.com", "google-2")),
                "student_role_required");
    }

    @Test
    void rejectsGoogleSubjectMismatchForExistingGoogleAccount() {
        User student = User.builder()
                .email("student@example.com")
                .role(Role.STUDENT)
                .provider(AuthProvider.GOOGLE)
                .providerId("original-subject")
                .isActive(true)
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(student));

        assertOauthError(
                () -> service.resolve(OAuth2ClientType.FLUTTER, googleProfile("student@example.com", "other-subject")),
                "provider_identity_mismatch");
    }

    @Test
    void rejectsUnverifiedEmail() {
        Map<String, Object> attributes = new HashMap<>(googleProfile("student@example.com", "google-1"));
        attributes.put("email_verified", false);

        assertOauthError(
                () -> service.resolve(OAuth2ClientType.FLUTTER, attributes),
                "email_not_verified");
        verify(userRepository, never()).findByEmail(any());
    }

    private Map<String, Object> googleProfile(String email, String subject) {
        return Map.of(
                "email", email,
                "sub", subject,
                "name", "Test User",
                "picture", "https://example.com/avatar.png",
                "email_verified", true);
    }

    private void assertOauthError(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable, String code) {
        assertThatThrownBy(callable)
                .isInstanceOf(OAuth2AuthenticationException.class)
                .satisfies(exception -> assertThat(((OAuth2AuthenticationException) exception)
                        .getError().getErrorCode()).isEqualTo(code));
    }
}
