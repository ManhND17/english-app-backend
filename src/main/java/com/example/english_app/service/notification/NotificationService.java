package com.example.english_app.service.notification;

import com.example.english_app.exception.ErrorCode;
import com.example.english_app.dto.request.DeviceTokenRequest;
import com.example.english_app.dto.response.NotificationResponse;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.notification.Notification;
import com.example.english_app.entity.notification.NotificationOutboxEvent;
import com.example.english_app.entity.notification.UserDeviceToken;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.notification.NotificationRepository;
import com.example.english_app.repository.notification.UserDeviceTokenRepository;
import com.example.english_app.repository.user.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.example.english_app.dto.response.PageResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import com.example.english_app.repository.notification.NotificationPushDeliveryRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {
    
    private final NotificationRepository notificationRepository;
    private final UserDeviceTokenRepository userDeviceTokenRepository;
    private final UserRepository userRepository;
    private final NotificationPushDeliveryRepository pushDeliveryRepository;
    private final NotificationOutboxService notificationOutboxService;

    @Transactional
    public void registerDeviceToken(DeviceTokenRequest request) {
        Long currentUserId = getCurrentUserId();
        // Someone else signed in on this device before (and the app could not unregister): their notifications must
        // not keep arriving here.
        userDeviceTokenRepository.deleteByTokenOfOtherUsers(request.getToken(), currentUserId);
        userDeviceTokenRepository.findByUserIdAndToken(currentUserId, request.getToken())
                .orElseGet(() -> {
                    User user = userRepository.getReferenceById(currentUserId);
                    UserDeviceToken token = UserDeviceToken.builder()
                        .user(user)
                        .token(request.getToken())
                        .deviceType(request.getDeviceType())
                        .build();
                    return userDeviceTokenRepository.save(token);
                });
        log.info("Device token registered for user: {}", currentUserId);        
    }

    @Transactional
    public void removeDeviceToken(String token) {
        Long currentUserId = getCurrentUserId();
        userDeviceTokenRepository.findByUserIdAndToken(currentUserId, token)
                .ifPresent(userDeviceTokenRepository::delete);
        log.info("Device token removed for user: {}", currentUserId);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getUserNotifications(Pageable pageable) {
        Long userId = getCurrentUserId();
        Page<NotificationResponse> page = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationResponse::fromEntity);
        return PageResponse.of(page);
    }

    /** Unread badge for the web/app header, without loading the list. */
    @Transactional(readOnly = true)
    public long countUnread() {
        Long userId = getCurrentUserId();
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        Long userId = getCurrentUserId();
        notificationRepository.markAsReadByIdAndUserId(notificationId, userId);
    }

    @Transactional
    public void markAllAsRead() {
        Long userId = getCurrentUserId();
        notificationRepository.markAllAsReadByUserId(userId);
    }

    /** Sent once per account when it is created: self sign-up, first Google sign-in, or created by an admin. */
    public void sendWelcome(User user) {
        String name = user.getFullName() == null || user.getFullName().isBlank() ? "bạn" : user.getFullName().trim();
        String body = user.getRole() == Role.STUDENT
                ? "Chào " + name + "! Hãy làm bài kiểm tra đầu vào để nhận lộ trình học phù hợp với trình độ của bạn. "
                        + "Chúc bạn học vui!"
                : "Chào " + name + "! Tài khoản của bạn đã sẵn sàng.";
        notificationOutboxService.enqueue(user.getId(), NotificationType.SYSTEM, "Chào mừng đến với English App",
                body, "welcome:" + user.getId());
    }

    @Transactional
    public void sendFromOutbox(NotificationOutboxEvent event) {
        if (notificationRepository.existsByOutboxEventId(event.getId())) {
            return;
        }
        User user = userRepository.getReferenceById(event.getRecipient().getId());
        notificationRepository.save(Notification.builder()
                .user(user)
                .title(event.getTitle())
                .body(event.getBody())
                .isRead(false)
                .type(event.getNotificationType())
                .target(event.getTarget())
                .outboxEventId(event.getId())
                .build());
        List<String> tokens = userDeviceTokenRepository.findByUserId(user.getId())
                .stream()
                .map(UserDeviceToken::getToken)
                .collect(Collectors.toList());
        pushDeliveryRepository.createDeliveries(event.getId(), tokens);
    }

    /** The signed-in user; never null: without one the request fails with 401 instead of running with no user. */
    public Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return userRepository.findByEmail(authentication.getName())
                .map(User::getId)
                .orElseThrow(ErrorCode.UNAUTHORIZED::toException);
    }

}
