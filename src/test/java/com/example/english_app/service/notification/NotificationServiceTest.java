package com.example.english_app.service.notification;

import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.notification.NotificationPushDeliveryRepository;
import com.example.english_app.repository.notification.NotificationRepository;
import com.example.english_app.repository.notification.UserDeviceTokenRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final NotificationService service = new NotificationService(notifications,
            mock(UserDeviceTokenRepository.class), users, mock(NotificationPushDeliveryRepository.class),
            mock(NotificationOutboxService.class));

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void withoutASignedInUserNothingRunsWithANullUser() {
        assertUnauthorized(() -> service.markAsRead(5L));
        assertUnauthorized(() -> service.getUserNotifications(null));

        verify(notifications, never()).markAsReadByIdAndUserId(any(), any());
        verify(notifications, never()).findByUserIdOrderByCreatedAtDesc(any(), any());
    }

    @Test
    void aTokenOfADeletedAccountIsUnauthorized() {
        signIn("gone@example.com");
        when(users.findByEmail("gone@example.com")).thenReturn(Optional.empty());

        assertUnauthorized(() -> service.markAllAsRead());
        verify(notifications, never()).markAllAsReadByUserId(anyLong());
    }

    @Test
    void theSignedInUserMarksOnlyTheirOwnNotification() {
        signIn("student@example.com");
        when(users.findByEmail("student@example.com")).thenReturn(Optional.of(User.builder().id(7L).build()));

        service.markAsRead(5L);

        verify(notifications).markAsReadByIdAndUserId(5L, 7L);
    }

    private static void signIn(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null, List.of()));
    }

    private static void assertUnauthorized(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(AppException.class,
                e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
    }
}
