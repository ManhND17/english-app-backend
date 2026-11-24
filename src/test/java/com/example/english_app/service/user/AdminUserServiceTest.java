package com.example.english_app.service.user;

import com.example.english_app.service.admin.AdminAuditService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.dto.request.UserUpdateRequest;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.UserStatsResponse;
import com.example.english_app.entity.enums.AuthProvider;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CourseRepository courseRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private AccountDataPurgeService accountDataPurgeService;
    @Mock private StoreRenewalCanceller storeRenewalCanceller;
    @Mock private NotificationService notificationService;
    @Mock private StoredFileStore storedFileStore;
    @Mock private AdminAuditService adminAuditService;

    @InjectMocks private AdminUserService adminUserService;

    private static UserCreateRequest request(String email) {
        UserCreateRequest request = new UserCreateRequest();
        request.setEmail(email);
        request.setPassword("Secret123!");
        request.setFullName("Teacher One");
        request.setRole(Role.TEACHER);
        return request;
    }

    @Test
    void createStoresTrimmedLowerCaseEmailSoTheAccountCanLogIn() {
        when(userRepository.existsByEmail("teacher@school.vn")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("hash");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = adminUserService.create(request("  Teacher@School.vn "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("teacher@school.vn");
        assertThat(saved.getValue().getProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(response.getEmail()).isEqualTo("teacher@school.vn");
        assertThat(response.getProvider()).isEqualTo("LOCAL");
    }

    @Test
    void createRequestValidationAcceptsPaddedEmailAndEnforcesBcryptBoundedComplexity() {
        UserCreateRequest valid = request("  Teacher@School.vn ");
        assertThat(VALIDATOR.validate(valid)).isEmpty();

        UserCreateRequest weakPassword = request("teacher@school.vn");
        weakPassword.setPassword("123456");
        Set<ConstraintViolation<UserCreateRequest>> weakViolations = VALIDATOR.validate(weakPassword);
        assertThat(weakViolations).isNotEmpty();

        UserCreateRequest tooLongPassword = request("teacher@school.vn");
        tooLongPassword.setPassword("Aa1!" + "a".repeat(69));
        Set<ConstraintViolation<UserCreateRequest>> longViolations = VALIDATOR.validate(tooLongPassword);
        assertThat(longViolations).isNotEmpty();
    }

    @Test
    void createRejectsEmailThatOnlyDiffersByCaseFromAnExistingAccount() {
        when(userRepository.existsByEmail("a@x.com")).thenReturn(true);

        assertThatThrownBy(() -> adminUserService.create(request("A@x.com")))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(notificationService, never()).sendWelcome(any(User.class));
    }

    @Test
    void updateUserRoleRevokesTokens() {
        User user = User.builder()
                .id(2L)
                .email("teacher@school.vn")
                .role(Role.TEACHER)
                .isActive(true)
                .tokenVersion(0)
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setRole(Role.STUDENT);

        UserResponse response = adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(response.getRole()).isEqualTo("STUDENT");
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void updateUserStatusRevokesTokens() {
        User user = User.builder()
                .id(2L)
                .email("student@school.vn")
                .role(Role.STUDENT)
                .isActive(true)
                .tokenVersion(2)
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setIsActive(false);

        UserResponse response = adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(response.getIsActive()).isFalse();
        assertThat(user.getTokenVersion()).isEqualTo(3);
    }

    @Test
    void updateUserWithoutRoleOrStatusChangeDoesNotRevokeTokens() {
        User user = User.builder()
                .id(2L)
                .fullName("Old Name")
                .role(Role.STUDENT)
                .isActive(true)
                .tokenVersion(0)
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setFullName("New Name");

        adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(user.getFullName()).isEqualTo("New Name");
        assertThat(user.getTokenVersion()).isEqualTo(0);
    }

    @Test
    void updateUserValidatesAvatarOwnershipAndQueuesPreviousOwnedAvatarForDeletion() {
        User user = User.builder()
                .id(2L)
                .role(Role.STUDENT)
                .isActive(true)
                .avatarUrl("https://cdn.example/old.png")
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(storedFileStore.isOwnedActiveImage("https://cdn.example/new.png", 2L)).thenReturn(false);
        when(storedFileStore.isOwnedActiveImage("https://cdn.example/new.png", 1L)).thenReturn(true);
        when(storedFileStore.isOwnedBy("https://cdn.example/old.png", 2L)).thenReturn(true);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setAvatarUrl("https://cdn.example/new.png");

        UserResponse response = adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(response.getAvatarUrl()).isEqualTo("https://cdn.example/new.png");
        verify(storedFileStore).queueDeletionByUrl("https://cdn.example/old.png");
    }

    @Test
    void updateUserRejectsUnownedAvatarUrl() {
        User user = User.builder()
                .id(2L)
                .role(Role.STUDENT)
                .isActive(true)
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(storedFileStore.isOwnedActiveImage("https://cdn.example/foreign.png", 2L)).thenReturn(false);
        when(storedFileStore.isOwnedActiveImage("https://cdn.example/foreign.png", 1L)).thenReturn(false);

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setAvatarUrl("https://cdn.example/foreign.png");

        assertThatThrownBy(() -> adminUserService.updateUser(2L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void updateUserRejectsDeletedAccount() {
        User deleted = User.builder()
                .id(2L)
                .role(Role.STUDENT)
                .isActive(false)
                .deletedAt(LocalDateTime.now())
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(deleted));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setFullName("Revived");

        assertThatThrownBy(() -> adminUserService.updateUser(2L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    @Test
    void adminCannotChangeOwnRole() {
        User admin = User.builder()
                .id(1L)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setRole(Role.TEACHER);

        assertThatThrownBy(() -> adminUserService.updateUser(1L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_CHANGE_OWN_ROLE);
    }

    @Test
    void adminCannotLockOwnAccountViaUpdate() {
        User admin = User.builder()
                .id(1L)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setIsActive(false);

        assertThatThrownBy(() -> adminUserService.updateUser(1L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_LOCK_OWN_ACCOUNT);
    }

    @Test
    void adminCannotDeactivateOwnAccount() {
        assertThatThrownBy(() -> adminUserService.deactivate(1L, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_LOCK_OWN_ACCOUNT);
    }

    @Test
    void cannotDemoteLastActiveAdmin() {
        User admin = User.builder()
                .id(2L)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.lockActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(2L));
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(admin));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setRole(Role.TEACHER);

        assertThatThrownBy(() -> adminUserService.updateUser(2L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_DEMOTE_LAST_ADMIN);
    }

    @Test
    void canDemoteAdminWhenMultipleAdminsExist() {
        User admin = User.builder()
                .id(2L)
                .role(Role.ADMIN)
                .isActive(true)
                .tokenVersion(0)
                .build();
        when(userRepository.lockActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(1L, 2L));
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(admin));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setRole(Role.TEACHER);

        UserResponse response = adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(response.getRole()).isEqualTo("TEACHER");
        assertThat(admin.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void cannotDeactivateLastActiveAdmin() {
        User admin = User.builder()
                .id(2L)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.lockActiveIdsByRole(Role.ADMIN)).thenReturn(List.of(2L));
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> adminUserService.deactivate(2L, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN);
    }

    @Test
    void deleteUserCannotDeleteLastActiveAdmin() {
        User admin = User.builder()
                .id(2L)
                .role(Role.ADMIN)
                .isActive(true)
                .build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));
        when(userRepository.countActiveByRole(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> adminUserService.deleteUser(2L, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_DEACTIVATE_LAST_ADMIN);

        verify(accountDataPurgeService, never()).hardDelete(any());
    }

    @Test
    void deactivateRevokesTokens() {
        User user = User.builder()
                .id(2L)
                .role(Role.STUDENT)
                .isActive(true)
                .tokenVersion(5)
                .build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = adminUserService.deactivate(2L, 1L);

        assertThat(response.getIsActive()).isFalse();
        assertThat(user.getTokenVersion()).isEqualTo(6);
    }

    @Test
    void updateUserTrimsNameAndClearsBlankPhone() {
        User user = User.builder().id(2L).role(Role.TEACHER).isActive(true).fullName("Old").phone("0912345678").build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setFullName("  New Name  ");
        updateRequest.setPhone("");

        UserResponse response = adminUserService.updateUser(2L, updateRequest, 1L);

        assertThat(response.getFullName()).isEqualTo("New Name");
        assertThat(response.getPhone()).isNull();
    }

    @Test
    void updateUserRejectsNameThatIsTooShortAfterTrimming() {
        User user = User.builder().id(2L).role(Role.TEACHER).isActive(true).fullName("Old").build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));

        UserUpdateRequest updateRequest = new UserUpdateRequest();
        updateRequest.setFullName(" a ");

        assertThatThrownBy(() -> adminUserService.updateUser(2L, updateRequest, 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        assertThat(user.getFullName()).isEqualTo("Old");
    }

    @Test
    void updateRequestValidationRejectsBlankNameAndBadPhoneButAllowsBlankPhone() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        UserUpdateRequest blankName = new UserUpdateRequest();
        blankName.setFullName("   ");
        assertThat(validator.validate(blankName)).isNotEmpty();

        UserUpdateRequest badPhone = new UserUpdateRequest();
        badPhone.setPhone("12345");
        assertThat(validator.validate(badPhone)).isNotEmpty();

        UserUpdateRequest clearPhone = new UserUpdateRequest();
        clearPhone.setPhone("");
        assertThat(validator.validate(clearPhone)).isEmpty();
    }

    @Test
    void getUsersPassesStatusFilterAndTreatsBlankKeywordAsNone() {
        PageRequest pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(userRepository.searchUsers(null, Role.TEACHER, false, pageable)).thenReturn(Page.empty(pageable));

        adminUserService.getUsers("   ", Role.TEACHER, false, pageable);

        verify(userRepository).searchUsers(null, Role.TEACHER, false, pageable);
    }

    @Test
    void getUsersRejectsUnknownSortColumn() {
        PageRequest pageable = PageRequest.of(0, 10, Sort.by("password"));

        assertThatThrownBy(() -> adminUserService.getUsers(null, null, null, pageable))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(userRepository, never()).searchUsers(any(), any(), any(), any());
    }

    @Test
    void getStatsCountsRolesAndLockedAccounts() {
        when(userRepository.countByRoleAndActive()).thenReturn(List.of(
                new Object[] { Role.ADMIN, true, 2L },
                new Object[] { Role.TEACHER, true, 5L },
                new Object[] { Role.TEACHER, false, 1L },
                new Object[] { Role.STUDENT, true, 40L },
                new Object[] { Role.STUDENT, false, 3L }));

        UserStatsResponse stats = adminUserService.getStats();

        assertThat(stats.getTotal()).isEqualTo(51);
        assertThat(stats.getAdmins()).isEqualTo(2);
        assertThat(stats.getTeachers()).isEqualTo(6);
        assertThat(stats.getStudents()).isEqualTo(43);
        assertThat(stats.getLocked()).isEqualTo(4);
    }

    @Test
    void resetPasswordEncodesNewPasswordAndRevokesTokens() {
        User user = User.builder().id(2L).role(Role.STUDENT).isActive(true).provider(AuthProvider.LOCAL)
                .password("old-hash").tokenVersion(3).build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewSecret1!")).thenReturn("new-hash");

        adminUserService.resetPassword(2L, "NewSecret1!", 1L);

        assertThat(user.getPassword()).isEqualTo("new-hash");
        assertThat(user.getTokenVersion()).isEqualTo(4);
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    void resetPasswordRejectsOwnAccount() {
        assertThatThrownBy(() -> adminUserService.resetPassword(1L, "NewSecret1!", 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.CANNOT_RESET_OWN_PASSWORD);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void resetPasswordRejectsGoogleAccount() {
        User user = User.builder().id(2L).role(Role.STUDENT).isActive(true).provider(AuthProvider.GOOGLE).build();
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> adminUserService.resetPassword(2L, "NewSecret1!", 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.GOOGLE_PASSWORD_RESET_NOT_ALLOWED);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void resetPasswordRejectsMissingAccount() {
        when(userRepository.findByIdForUpdate(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminUserService.resetPassword(9L, "NewSecret1!", 1L))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    @Test
    void auditDetailNamesTheRoleChangeAndTheLockWithoutPersonalData() {
        User saved = User.builder().id(9L).fullName("Lan").email("lan@example.com").role(Role.TEACHER)
                .isActive(false).build();

        assertThat(AdminUserService.updateDetail(Role.STUDENT, saved, true))
                .isEqualTo("Vai trò STUDENT → TEACHER · Khóa tài khoản");
        assertThat(AdminUserService.updateDetail(null, saved, false)).isEqualTo("Sửa thông tin");
    }
}
