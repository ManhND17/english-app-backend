package com.example.english_app.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.dto.response.UserResponse;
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
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CourseRepository courseRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private AccountDataPurgeService accountDataPurgeService;
    @Mock private StoreRenewalCanceller storeRenewalCanceller;
    @Mock private NotificationService notificationService;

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
    void createRejectsEmailThatOnlyDiffersByCaseFromAnExistingAccount() {
        when(userRepository.existsByEmail("a@x.com")).thenReturn(true);

        assertThatThrownBy(() -> adminUserService.create(request("A@x.com")))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(notificationService, never()).sendWelcome(any(User.class));
    }
}
