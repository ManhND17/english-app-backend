package com.example.english_app.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.english_app.dto.request.UpdateProfileRequest;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.StoredFileStore;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private StoredFileStore storedFileStore;

    @InjectMocks private UserService userService;

    @Test
    void updateProfile_allowsOwnedAvatarUrlAndQueuesReplacedOwnedAvatar() {
        User user = User.builder()
                .id(10L)
                .email("student@example.com")
                .fullName("Old Name")
                .avatarUrl("https://cloudinary.test/old-avatar.png")
                .role(Role.STUDENT)
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(storedFileStore.isOwnedActiveImage("https://cloudinary.test/my-avatar.png", 10L)).thenReturn(true);
        when(storedFileStore.isOwnedBy("https://cloudinary.test/old-avatar.png", 10L)).thenReturn(true);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("New Name")
                .phone("0123456789")
                .avatarUrl("https://cloudinary.test/my-avatar.png")
                .build();

        UserResponse response = userService.updateProfile("student@example.com", request);

        assertThat(response.getFullName()).isEqualTo("New Name");
        assertThat(response.getAvatarUrl()).isEqualTo("https://cloudinary.test/my-avatar.png");
        assertThat(user.getAvatarUrl()).isEqualTo("https://cloudinary.test/my-avatar.png");
        verify(storedFileStore).queueDeletionByUrl("https://cloudinary.test/old-avatar.png");
    }

    @Test
    void updateProfile_rejectsUnownedOrNonImageAvatarUrl() {
        User user = User.builder()
                .id(10L)
                .email("student@example.com")
                .role(Role.STUDENT)
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(storedFileStore.isOwnedActiveImage("https://cloudinary.test/victim-avatar.png", 10L)).thenReturn(false);

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("New Name")
                .avatarUrl("https://cloudinary.test/victim-avatar.png")
                .build();

        assertThatThrownBy(() -> userService.updateProfile("student@example.com", request))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void updateProfile_allowsKeepingExistingAvatarWithoutRecheckingOwnership() {
        User user = User.builder()
                .id(10L)
                .email("student@example.com")
                .fullName("Name")
                .avatarUrl("https://cloudinary.test/existing.png")
                .role(Role.STUDENT)
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("Updated Name")
                .avatarUrl("https://cloudinary.test/existing.png")
                .build();

        UserResponse response = userService.updateProfile("student@example.com", request);

        assertThat(response.getFullName()).isEqualTo("Updated Name");
        verify(storedFileStore, never()).isOwnedActiveImage(any(), any());
        verify(storedFileStore, never()).queueDeletionByUrl(any());
    }

    @Test
    void updateProfile_allowsClearingAvatarAndQueuesOwnedAvatarDeletion() {
        User user = User.builder()
                .id(10L)
                .email("student@example.com")
                .fullName("Name")
                .avatarUrl("https://cloudinary.test/existing.png")
                .role(Role.STUDENT)
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(user));
        when(storedFileStore.isOwnedBy("https://cloudinary.test/existing.png", 10L)).thenReturn(true);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("Name")
                .avatarUrl("")
                .build();

        UserResponse response = userService.updateProfile("student@example.com", request);

        assertThat(response.getAvatarUrl()).isNull();
        assertThat(user.getAvatarUrl()).isNull();
        verify(storedFileStore).queueDeletionByUrl("https://cloudinary.test/existing.png");
    }

    @Test
    void getCurrentUser_rejectsSoftDeletedAccount() {
        User deleted = User.builder()
                .id(10L)
                .email("student@example.com")
                .deletedAt(LocalDateTime.now())
                .build();
        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> userService.getCurrentUser("student@example.com"))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }
}
