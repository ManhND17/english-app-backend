package com.example.english_app.service.user;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.service.storage.StoredFileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountIdentityAnonymizerTest {

    @Mock private PasswordEncoder passwordEncoder;
    @Mock private StoredFileStore storedFileStore;

    @Test
    void anonymize_releasesEmailAndRemovesLoginIdentityImmediately() {
        User user = User.builder()
                .id(42L)
                .email("student@example.com")
                .password("old-hash")
                .phone("0900000000")
                .fullName("Student")
                .avatarUrl("https://cdn.example/avatar.png")
                .provider(AuthProvider.GOOGLE)
                .providerId("google-id")
                .role(Role.STUDENT)
                .isActive(true)
                .onboardingCompleted(true)
                .tokenVersion(0)
                .build();
        when(passwordEncoder.encode(anyString())).thenReturn("random-hash");
        when(storedFileStore.isOwnedBy("https://cdn.example/avatar.png", 42L)).thenReturn(true);
        AccountIdentityAnonymizer anonymizer =
                new AccountIdentityAnonymizer(passwordEncoder, storedFileStore);

        anonymizer.anonymize(user);

        assertThat(user.getEmail()).startsWith("deleted+").endsWith("@deleted.invalid");
        assertThat(user.getPassword()).isEqualTo("random-hash");
        assertThat(user.getPhone()).isNull();
        assertThat(user.getFullName()).isEqualTo("Deleted User");
        assertThat(user.getAvatarUrl()).isNull();
        assertThat(user.getProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(user.getProviderId()).isNull();
        assertThat(user.getIsActive()).isFalse();
        assertThat(user.getOnboardingCompleted()).isFalse();
        assertThat(user.getTokenVersion()).isEqualTo(1);
        verify(storedFileStore).queueDeletionByUrl("https://cdn.example/avatar.png");
    }

    @Test
    void anonymize_doesNotQueueUnownedAvatarForDeletion() {
        User user = User.builder()
                .id(42L)
                .email("student@example.com")
                .avatarUrl("https://cdn.example/shared-or-foreign.png")
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        when(passwordEncoder.encode(anyString())).thenReturn("random-hash");
        when(storedFileStore.isOwnedBy("https://cdn.example/shared-or-foreign.png", 42L)).thenReturn(false);
        AccountIdentityAnonymizer anonymizer =
                new AccountIdentityAnonymizer(passwordEncoder, storedFileStore);

        anonymizer.anonymize(user);

        assertThat(user.getAvatarUrl()).isNull();
        verify(storedFileStore, never()).queueDeletionByUrl(anyString());
    }

    @Test
    void anonymize_isIdempotentForExistingTombstone() {
        User user = User.builder()
                .email("deleted+abc@deleted.invalid")
                .fullName("Deleted User")
                .role(Role.STUDENT)
                .isActive(false)
                .build();
        AccountIdentityAnonymizer anonymizer =
                new AccountIdentityAnonymizer(passwordEncoder, storedFileStore);

        anonymizer.anonymize(user);

        assertThat(user.getEmail()).isEqualTo("deleted+abc@deleted.invalid");
        verify(passwordEncoder, never()).encode(anyString());
        verify(storedFileStore, never()).queueDeletionByUrl(anyString());
    }
}
