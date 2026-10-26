package com.example.english_app.service.user;

import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.dto.request.UserUpdateRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;
import com.example.english_app.util.EmailUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminUserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourseRepository courseRepository;
    private final AssignmentRepository assignmentRepository;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final AccountDataPurgeService accountDataPurgeService;
    private final StoreRenewalCanceller storeRenewalCanceller;
    private final NotificationService notificationService;
    private final StoredFileStore storedFileStore;

    public PageResponse<UserResponse> getUsers(String keyword, Role role, Pageable pageable) {
        Page<User> userPage = userRepository.searchUsers(keyword, role, pageable);

        return PageResponse.of(userPage.map(this::toUserResponse));
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String email = EmailUtils.normalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(request.getPhone())
                .role(request.getRole())
                .provider(AuthProvider.LOCAL)
                .isActive(true)
                .onboardingCompleted(false)
                .build();

        User created = userRepository.saveAndFlush(user);
        notificationService.sendWelcome(created);
        return toUserResponse(created);
    }

    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request, Long actorId) {
        if (actorId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }

        boolean couldReduceAdmins = (request.getRole() != null && request.getRole() != Role.ADMIN)
                || Boolean.FALSE.equals(request.getIsActive());
        // Lock active admins in id order before locking target row to avoid deadlocks when two admins update each other
        List<Long> lockedActiveAdmins = couldReduceAdmins
                ? userRepository.lockActiveIdsByRole(Role.ADMIN)
                : List.of();

        User user = findActiveUserForUpdate(id);

        boolean roleChanged = request.getRole() != null && request.getRole() != user.getRole();
        boolean statusChanged = request.getIsActive() != null && !request.getIsActive().equals(user.getIsActive());

        if (id.equals(actorId)) {
            if (roleChanged) {
                throw ErrorCode.CANNOT_CHANGE_OWN_ROLE.toException();
            }
            if (Boolean.FALSE.equals(request.getIsActive()) && Boolean.TRUE.equals(user.getIsActive())) {
                throw ErrorCode.CANNOT_LOCK_OWN_ACCOUNT.toException();
            }
        }

        if (isActiveAdmin(user)) {
            boolean demotingAdmin = request.getRole() != null && request.getRole() != Role.ADMIN;
            boolean deactivatingAdmin = Boolean.FALSE.equals(request.getIsActive()) && Boolean.TRUE.equals(user.getIsActive());

            if ((demotingAdmin || deactivatingAdmin) && lockedActiveAdmins.size() <= 1) {
                if (demotingAdmin) {
                    throw ErrorCode.CANNOT_DEMOTE_LAST_ADMIN.toException();
                }
                throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
            }
        }

        String previousAvatarUrl = user.getAvatarUrl();

        if (request.getFullName() != null) {
            user.setFullName(request.getFullName());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }
        if (request.getAvatarUrl() != null) {
            applyAvatarUpdate(user, request.getAvatarUrl(), actorId);
        }
        if (roleChanged) {
            user.setRole(request.getRole());
        }
        if (statusChanged) {
            user.setIsActive(request.getIsActive());
        }

        if (roleChanged || statusChanged) {
            user.revokeTokens();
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

    @Transactional
    public UserResponse activate(Long id) {
        User user = findActiveUserForUpdate(id);
        user.setIsActive(true);

        return toUserResponse(userRepository.saveAndFlush(user));
    }

    @Transactional
    public UserResponse deactivate(Long id, Long actorId) {
        if (actorId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (id.equals(actorId)) {
            throw ErrorCode.CANNOT_LOCK_OWN_ACCOUNT.toException();
        }

        List<Long> lockedActiveAdmins = userRepository.lockActiveIdsByRole(Role.ADMIN);
        User user = findActiveUserForUpdate(id);

        if (isActiveAdmin(user) && lockedActiveAdmins.size() <= 1) {
            throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
        }

        if (Boolean.TRUE.equals(user.getIsActive())) {
            user.setIsActive(false);
            user.revokeTokens();
        }

        return toUserResponse(userRepository.saveAndFlush(user));
    }

    public void deleteUser(Long id, Long actorId) {
        if (actorId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (id.equals(actorId)) {
            throw ErrorCode.CANNOT_DELETE_OWN_ACCOUNT.toException();
        }
        User target = userRepository.findById(id)
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (isActiveAdmin(target) && userRepository.countActiveByRole(Role.ADMIN) <= 1) {
            throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
        }
        if (courseRepository.existsByTeacherId(id) || assignmentRepository.existsByTeacherId(id)
                || teachingMaterialRepository.existsByTeacherId(id)) {
            throw ErrorCode.USER_OWNS_CLASSROOM_DATA.toException();
        }
        storeRenewalCanceller.cancelRenewals(id);
        accountDataPurgeService.hardDelete(id);
    }

    private User findActiveUserForUpdate(Long id) {
        return userRepository.findByIdForUpdate(id)
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    private void applyAvatarUpdate(User user, String rawAvatarUrl, Long actorId) {
        if (rawAvatarUrl.isBlank()) {
            user.setAvatarUrl(null);
            return;
        }
        String trimmed = rawAvatarUrl.trim();
        if (!trimmed.equals(user.getAvatarUrl())
                && !storedFileStore.isOwnedActiveImage(trimmed, user.getId())
                && !storedFileStore.isOwnedActiveImage(trimmed, actorId)) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        user.setAvatarUrl(trimmed);
    }

    private boolean isActiveAdmin(User user) {
        return user.getRole() == Role.ADMIN
                && Boolean.TRUE.equals(user.getIsActive())
                && user.getDeletedAt() == null;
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
