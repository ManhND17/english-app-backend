package com.example.english_app.service.user;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;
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

    public PageResponse<UserResponse> getUsers(String keyword, Role role, Pageable pageable) {
        Page<User> userPage = userRepository.searchUsers(keyword, role, pageable);

        return PageResponse.of(userPage.map(this::toUserResponse));
    }

    public UserResponse create(UserCreateRequest request) {
        String email = EmailUtils.normalize(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw ErrorCode.EMAIL_ALREADY_EXISTS.toException();
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .phone(request.getPhone())
                .role(request.getRole())
                .provider(AuthProvider.LOCAL)
                .isActive(true)
                .build();

        User created = userRepository.saveAndFlush(user);
        notificationService.sendWelcome(created);
        return toUserResponse(created);
    }

    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request, Long actorId) {
        User user = userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        boolean roleChanged = request.getRole() != null && request.getRole() != user.getRole();
        boolean statusChanged = request.getIsActive() != null && !request.getIsActive().equals(user.getIsActive());

        if (id.equals(actorId)) {
            if (roleChanged) {
                throw ErrorCode.CANNOT_CHANGE_OWN_ROLE.toException();
            }
            if (request.getIsActive() != null && !request.getIsActive() && Boolean.TRUE.equals(user.getIsActive())) {
                throw ErrorCode.CANNOT_LOCK_OWN_ACCOUNT.toException();
            }
        }

        if (isActiveAdmin(user)) {
            boolean demotingAdmin = request.getRole() != null && request.getRole() != Role.ADMIN;
            boolean deactivatingAdmin = request.getIsActive() != null && !request.getIsActive() && Boolean.TRUE.equals(user.getIsActive());

            if ((demotingAdmin || deactivatingAdmin) && userRepository.countActiveByRole(Role.ADMIN) <= 1) {
                if (demotingAdmin) {
                    throw ErrorCode.CANNOT_DEMOTE_LAST_ADMIN.toException();
                }
                throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
            }
        }

        if (request.getFullName() != null)
            user.setFullName(request.getFullName());
        if (request.getPhone() != null)
            user.setPhone(request.getPhone());
        if (request.getAvatarUrl() != null)
            user.setAvatarUrl(request.getAvatarUrl());
        if (roleChanged)
            user.setRole(request.getRole());
        if (statusChanged)
            user.setIsActive(request.getIsActive());

        if (roleChanged || statusChanged) {
            user.revokeTokens();
        }

        return toUserResponse(userRepository.saveAndFlush(user));
    }

    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        return updateUser(id, request, null);
    }

    @Transactional
    public UserResponse activate(Long id) {
        User user = userRepository.findByIdForUpdate(id).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        user.setIsActive(true);

        return toUserResponse(userRepository.saveAndFlush(user));
    }

    @Transactional
    public UserResponse deactivate(Long id, Long actorId) {
        if (id.equals(actorId)) {
            throw ErrorCode.CANNOT_LOCK_OWN_ACCOUNT.toException();
        }

        User user = userRepository.findByIdForUpdate(id).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (isActiveAdmin(user) && userRepository.countActiveByRole(Role.ADMIN) <= 1) {
            throw ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN.toException();
        }

        if (Boolean.TRUE.equals(user.getIsActive())) {
            user.setIsActive(false);
            user.revokeTokens();
        }

        return toUserResponse(userRepository.saveAndFlush(user));
    }

    public UserResponse deactivate(Long id) {
        return deactivate(id, null);
    }

    private boolean isActiveAdmin(User user) {
        return user.getRole() == Role.ADMIN
                && Boolean.TRUE.equals(user.getIsActive())
                && user.getDeletedAt() == null;
    }

    public void deleteUser(Long id, Long actorId) {
        if (id.equals(actorId)) {
            throw ErrorCode.CANNOT_DELETE_OWN_ACCOUNT.toException();
        }
        if (!userRepository.existsById(id)) {
            throw ErrorCode.USER_NOT_FOUND.toException();
        }
        if (courseRepository.existsByTeacherId(id) || assignmentRepository.existsByTeacherId(id)
                || teachingMaterialRepository.existsByTeacherId(id)) {
            throw ErrorCode.USER_OWNS_CLASSROOM_DATA.toException();
        }
        storeRenewalCanceller.cancelRenewals(id);
        accountDataPurgeService.hardDelete(id);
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
