package com.example.english_app.controller;

import com.example.english_app.dto.request.DeviceTokenRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.NotificationResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.service.notification.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification", description = "APIs for Push Notifications")
public class NotificationController {

    private final NotificationService notificationService;

    @PostMapping("/token")
    @Operation(summary = "Register FCM device token for push notifications")
    public ResponseEntity<ApiResponse<String>> registerToken(@Valid @RequestBody DeviceTokenRequest request) {
        notificationService.registerDeviceToken(request);
        return ResponseEntity.ok(ApiResponse.success("Token registered successfully"));
    }

    @DeleteMapping("/token")
    @Operation(summary = "Remove FCM device token (Call this on Logout)")
    public ResponseEntity<ApiResponse<String>> removeToken(@RequestParam String token) {
        notificationService.removeDeviceToken(token);
        return ResponseEntity.ok(ApiResponse.success("Token removed successfully"));
    }

    @GetMapping
    @Operation(summary = "Get paginated user notifications")
    public ResponseEntity<ApiResponse<PageResponse<NotificationResponse>>> getNotifications(Pageable pageable) {
        PageResponse<NotificationResponse> response = notificationService.getUserNotifications(pageable);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Count unread notifications of the current user")
    public ResponseEntity<ApiResponse<Long>> countUnread() {
        return ResponseEntity.ok(ApiResponse.success(notificationService.countUnread()));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a specific notification as read")
    public ResponseEntity<ApiResponse<String>> markAsRead(@PathVariable Long id) {
        notificationService.markAsRead(id);
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read"));
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ResponseEntity<ApiResponse<String>> markAllAsRead() {
        notificationService.markAllAsRead();
        return ResponseEntity.ok(ApiResponse.success("All notifications marked as read"));
    }

    @PostMapping("/test-send")
    @Operation(summary = "Test sending a push notification to yourself (dùng để test FCM)")
    public ResponseEntity<ApiResponse<String>> testSendNotification(
            @RequestParam String title, 
            @RequestParam String message, 
            @RequestParam(defaultValue = "SYSTEM") String type) {
        // Gửi thử thông báo tới chính user đang đăng nhập
        Long currentUserId = notificationService.getCurrentUserId();
        if (currentUserId == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized", "Vui lòng đăng nhập để test"));
        }
        notificationService.sendToUser(currentUserId, title, message, type);
        return ResponseEntity.ok(ApiResponse.success("Đã đưa thông báo vào hàng đợi (Outbox), chuẩn bị bắn Push Notification tới app!"));
    }
}
