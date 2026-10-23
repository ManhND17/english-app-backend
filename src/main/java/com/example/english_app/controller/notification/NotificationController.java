package com.example.english_app.controller.notification;

import com.example.english_app.dto.request.AnnouncementRequest;
import com.example.english_app.dto.request.DeviceTokenRequest;
import com.example.english_app.dto.response.AnnouncementResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.NotificationResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.entity.notification.Announcement;
import com.example.english_app.service.notification.AnnouncementService;
import com.example.english_app.service.notification.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notification", description = "APIs for Push Notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final AnnouncementService announcementService;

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
            return ResponseEntity.status(401).body(ApiResponse.error("Vui lòng đăng nhập để test"));
        }
        notificationService.sendToUser(currentUserId, title, message, type);
        return ResponseEntity.ok(ApiResponse.success("Đã đưa thông báo vào hàng đợi (Outbox), chuẩn bị bắn Push Notification tới app!"));
    }

    // Announcements and assignment reminders sent by teachers and admins.

    @GetMapping("/announcements")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    @Operation(summary = "Lịch sử thông báo đã gửi",
            description = "Admin xem mọi thông báo; giáo viên xem thông báo của mình. kind: ANNOUNCEMENT, "
                    + "ASSIGNMENT_REMINDER hoặc bỏ trống.")
    public ResponseEntity<ApiResponse<PageResponse<AnnouncementResponse>>> listAnnouncements(
            @RequestParam(required = false) Announcement.Kind kind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(announcementService.list(
                notificationService.getCurrentUserId(), kind,
                PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))));
    }

    @PostMapping("/announcements")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    @Operation(summary = "Gửi thông báo",
            description = "audience COURSE (cần courseId): học viên đang học của lớp, giáo viên chỉ gửi lớp mình dạy. "
                    + "ALL_STUDENTS, ALL_TEACHERS, ALL_USERS: chỉ Admin.")
    public ResponseEntity<ApiResponse<AnnouncementResponse>> sendAnnouncement(
            @Valid @RequestBody AnnouncementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                announcementService.send(notificationService.getCurrentUserId(), request), "Đã gửi thông báo"));
    }

    @GetMapping("/announcements/courses/{courseId}/assignments")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    @Operation(summary = "Bài tập của một lớp kèm số học viên chưa nộp, để chọn nhắc nộp")
    public ResponseEntity<ApiResponse<List<AnnouncementResponse.ReminderAssignment>>> reminderAssignments(
            @PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(
                announcementService.courseAssignments(notificationService.getCurrentUserId(), courseId)));
    }

    @GetMapping("/announcements/assignments/{assignmentId}/pending-students")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    @Operation(summary = "Học viên chưa nộp một bài tập (giáo viên của lớp hoặc Admin)")
    public ResponseEntity<ApiResponse<List<AnnouncementResponse.PendingStudent>>> pendingStudents(
            @PathVariable Long assignmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                announcementService.pendingStudents(notificationService.getCurrentUserId(), assignmentId)));
    }

    @PostMapping("/announcements/assignment-reminders")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    @Operation(summary = "Nhắc học viên nộp bài",
            description = "Gửi thông báo ASSIGNMENT_DUE cho học viên chưa nộp (studentIds bỏ trống = tất cả). "
                    + "Mỗi học viên nhận tối đa một lời nhắc cho một bài tập trong mỗi giờ.")
    public ResponseEntity<ApiResponse<AnnouncementResponse.ReminderResult>> remind(
            @Valid @RequestBody AnnouncementRequest.Reminder request) {
        return ResponseEntity.ok(ApiResponse.success(
                announcementService.remind(notificationService.getCurrentUserId(), request), "Đã gửi lời nhắc"));
    }
}
