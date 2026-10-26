package com.example.english_app.service.user;

import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.user.User;
import com.example.english_app.service.storage.StoredFileStore;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class AccountIdentityAnonymizer {

    private static final String TOMBSTONE_PREFIX = "deleted+";
    private static final String TOMBSTONE_DOMAIN = "@deleted.invalid";

    private final PasswordEncoder passwordEncoder;
    private final StoredFileStore storedFileStore;

    public void anonymize(User user) {
        user.setIsActive(false);
        user.revokeTokens();
        if (isAnonymized(user)) {
            return;
        }

        if (user.getAvatarUrl() != null
                && !user.getAvatarUrl().isBlank()
                && user.getId() != null
                && storedFileStore.isOwnedBy(user.getAvatarUrl(), user.getId())) {
            storedFileStore.queueDeletionByUrl(user.getAvatarUrl());
        }

        String tombstoneId = UUID.randomUUID().toString();
        user.setEmail(TOMBSTONE_PREFIX + tombstoneId + TOMBSTONE_DOMAIN);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setPhone(null);
        user.setFullName("Deleted User");
        user.setAvatarUrl(null);
        user.setProvider(AuthProvider.LOCAL);
        user.setProviderId(null);
        user.setLocale("vi");
        user.setOnboardingCompleted(false);
    }

    public boolean isAnonymized(User user) {
        String email = user.getEmail();
        return email != null
                && email.startsWith(TOMBSTONE_PREFIX)
                && email.endsWith(TOMBSTONE_DOMAIN);
    }
}
