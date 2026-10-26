package com.example.english_app.service.user;

import com.example.english_app.dto.request.UpdateProfileRequest;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final StoredFileStore storedFileStore;

    public UserResponse getCurrentUser(String email) {
        User user = findActiveUser(email);
        return toUserResponse(user);
    }

    public UserResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = findActiveUser(email);
        String previousAvatarUrl = user.getAvatarUrl();

        if (request.getFullName() != null) {
            user.setFullName(request.getFullName());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }

        if (request.getAvatarUrl() != null && !request.getAvatarUrl().isBlank()) {
            String avatarUrl = request.getAvatarUrl().trim();
            if (!avatarUrl.equals(previousAvatarUrl)
                    && !storedFileStore.isOwnedActiveImage(avatarUrl, user.getId())) {
                throw ErrorCode.ACCESS_DENIED.toException();
            }
            user.setAvatarUrl(avatarUrl);
        } else if (request.getAvatarUrl() != null) {
            user.setAvatarUrl(null);
        }

        User saved = userRepository.saveAndFlush(user);
        if (previousAvatarUrl != null
                && !previousAvatarUrl.isBlank()
                && !Objects.equals(previousAvatarUrl, saved.getAvatarUrl())
                && storedFileStore.isOwnedBy(previousAvatarUrl, saved.getId())) {
            storedFileStore.queueDeletionByUrl(previousAvatarUrl);
        }

        return toUserResponse(saved);
    }

    private User findActiveUser(String email) {
        return userRepository.findByEmail(EmailUtils.normalize(email))
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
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
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
