package com.example.english_app.service.user;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.dto.request.UserUpdateRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.UserStatsResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.admin.AdminAuditService;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;
import com.example.english_app.util.EmailUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminUserService {
    /** Columns the admin list may be sorted by; anything else would fail inside the JPQL query as a 500. */
    private static final Set<String> SORTABLE_COLUMNS = Set.of("id", "fullName", "email", "createdAt");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourseRepository courseRepository;
    private final AssignmentRepository assignmentRepository;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final AccountDataPurgeService accountDataPurgeService;
    private final StoreRenewalCanceller storeRenewalCanceller;
    private final NotificationService notificationService;
    private final StoredFileStore storedFileStore;
    private final AdminAuditService adminAuditService;

    public PageResponse<UserResponse> getUsers(String keyword, Role role, Boolean isActive, Pageable pageable) {
        for (var order : pageable.getSort()) {
            if (!SORTABLE_COLUMNS.contains(order.getProperty())) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
        }
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<User> userPage = userRepository.searchUsers(normalizedKeyword, role, isActive, pageable);

        return PageResponse.of(userPage.map(this::toUserResponse));
    }

    public UserStatsResponse getStats() {
        long admins = 0;
        long teachers = 0;
        long students = 0;
        long locked = 0;
        for (Object[] row : userRepository.countByRoleAndActive()) {
            Role role = (Role) row[0];
            boolean active = Boolean.TRUE.equals(row[1]);
            long count = ((Number) row[2]).longValue();
            switch (role) {
                case ADMIN -> admins += count;
                case TEACHER -> teachers += count;
                case STUDENT -> students += count;
            }
            if (!active) {
                locked += count;
            }
        }
        return UserStatsResponse.builder()
                .total(admins + teachers + students)
                .admins(admins)
                .teachers(teachers)
                .students(students)
                .locked(locked)
                .build();
    }

    @Transactional
    public void resetPassword(Long id, String newPassword, Long actorId) {
        if (actorId == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (id.equals(actorId)) {
            throw ErrorCode.CANNOT_RESET_OWN_PASSWORD.toException();
        }
        User user = findActiveUserForUpdate(id);
        if (AuthProvider.GOOGLE.equals(user.getProvider())) {
            throw ErrorCode.GOOGLE_PASSWORD_RESET_NOT_ALLOWED.toException();
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        // Whoever knew the old password (or holds a session) is signed out.
        user.revokeTokens();
        userRepository.saveAndFlush(user);
        adminAuditService.record(AdminAuditAction.USER_PASSWORD_RESET, id, null, null);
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
        adminAuditService.record(AdminAuditAction.USER_CREATED, created.getId(), null, "Vai trò " + created.getRole());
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
        Role previousRole = user.getRole();

        if (request.getFullName() != null) {
            String fullName = request.getFullName().trim();
            if (fullName.length() < 2) {
                throw ErrorCode.INVALID_REQUEST.toException();
            }
            user.setFullName(fullName);
        }
        if (request.getPhone() != null) {
            String phone = request.getPhone().trim();
            user.setPhone(phone.isEmpty() ? null : phone);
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
        adminAuditService.record(AdminAuditAction.USER_UPDATED, id, null,
                updateDetail(roleChanged ? previousRole : null, saved, statusChanged));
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

        UserResponse response = toUserResponse(userRepository.saveAndFlush(user));
        adminAuditService.record(AdminAuditAction.USER_ACTIVATED, id, null, null);
        return response;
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

        UserResponse response = toUserResponse(userRepository.saveAndFlush(user));
        adminAuditService.record(AdminAuditAction.USER_DEACTIVATED, id, null, null);
        return response;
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
        adminAuditService.record(AdminAuditAction.USER_DELETED, id, null, "Vai trò " + target.getRole());
    }

    /** What changed, without personal data: the role, the lock, or "other details". */
    static String updateDetail(Role previousRole, User saved, boolean statusChanged) {
        List<String> parts = new ArrayList<>();
        if (previousRole != null) {
            parts.add("Vai trò " + previousRole + " → " + saved.getRole());
        }
        if (statusChanged) {
            parts.add(Boolean.TRUE.equals(saved.getIsActive()) ? "Mở khóa tài khoản" : "Khóa tài khoản");
        }
        return parts.isEmpty() ? "Sửa thông tin" : String.join(" · ", parts);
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
