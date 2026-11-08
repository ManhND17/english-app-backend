package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.LiveSessionJoinResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseLiveScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/student/courses")
@RequiredArgsConstructor
@Tag(name = "Student Live Sessions", description = "Vào phòng học trực tuyến và tự động điểm danh cho học viên Pro Max")
@PreAuthorize("hasRole('STUDENT')")
public class StudentLiveSessionController {

    private final CourseLiveScheduleService courseLiveScheduleService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Vào phòng học trực tuyến & Tự động điểm danh",
            description = "Mở link trước giờ học 15 phút đến khi kết thúc. Tự động ghi nhận chuyên cần và cộng thời gian học vào hoạt động ngày.")
    @PostMapping("/{courseId}/activities/{activityId}/join-live")
    public ResponseEntity<ApiResponse<LiveSessionJoinResponse>> joinLiveSession(
            @PathVariable Long courseId,
            @PathVariable Long activityId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLiveScheduleService.joinLiveSession(courseId, activityId, getCurrentUserId())
        ));
    }
}
