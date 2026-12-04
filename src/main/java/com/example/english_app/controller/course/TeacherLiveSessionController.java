package com.example.english_app.controller.course;

import com.example.english_app.dto.request.course.ApplyLiveScheduleRequest;
import com.example.english_app.dto.request.course.UpdateLiveAttendanceRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.course.ApplyLiveScheduleResponse;
import com.example.english_app.dto.response.course.LiveAttendanceResponse;
import com.example.english_app.dto.response.course.StudentLiveAttendanceDto;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.course.CourseLiveScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/teacher/courses")
@RequiredArgsConstructor
@Tag(name = "Teacher Live Sessions", description = "Quản lý xếp lịch định kỳ và điểm danh trực tuyến cho giáo viên")
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
public class TeacherLiveSessionController {

    private final CourseLiveScheduleService courseLiveScheduleService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Áp dụng khung giờ trực tuyến định kỳ cho các tuần",
            description = "Tự động tạo các buổi học trực tuyến theo khung giờ định kỳ cho các tuần, tự động phát hiện và bỏ qua các tuần bị trùng lịch.")
    @PostMapping("/{courseId}/live-sessions/apply-schedule")
    public ResponseEntity<ApiResponse<ApplyLiveScheduleResponse>> applySchedule(
            @PathVariable Long courseId,
            @Valid @RequestBody ApplyLiveScheduleRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLiveScheduleService.applyRecurringSchedule(courseId, request, getCurrentUserId())
        ));
    }

    @Operation(summary = "Lịch dạy trực tuyến 7 ngày của giáo viên phụ trách khóa học, ở mọi khóa của giáo viên đó",
            description = "Dùng khi xếp buổi live để thấy giờ bận. from (yyyy-MM-dd) mặc định thứ Hai tuần này; "
                    + "chỉ tuần đã công bố, gồm cả buổi đã hủy (liveStatus = CANCELLED).")
    @GetMapping("/{courseId}/live-sessions/teacher-schedule")
    public ResponseEntity<ApiResponse<WeekSchedule>> getTeacherSchedule(
            @PathVariable Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLiveScheduleService.getTeacherWeek(courseId, from, getCurrentUserId())));
    }

    @Operation(summary = "Lấy danh sách điểm danh buổi học trực tuyến",
            description = "Xem toàn bộ học viên của khóa học, thời gian vào phòng, số phút học và trạng thái chuyên cần.")
    @GetMapping("/{courseId}/activities/{activityId}/attendances")
    public ResponseEntity<ApiResponse<LiveAttendanceResponse>> getAttendances(
            @PathVariable Long courseId,
            @PathVariable Long activityId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLiveScheduleService.getLiveAttendances(courseId, activityId, getCurrentUserId())
        ));
    }

    @Operation(summary = "Cập nhật trạng thái điểm danh học viên thủ công",
            description = "Cho phép giáo viên sửa trạng thái điểm danh (ON_TIME, LATE, ABSENT, EXCUSED) và ghi chú.")
    @PutMapping("/{courseId}/activities/{activityId}/attendances/{studentId}")
    public ResponseEntity<ApiResponse<StudentLiveAttendanceDto>> updateAttendance(
            @PathVariable Long courseId,
            @PathVariable Long activityId,
            @PathVariable Long studentId,
            @Valid @RequestBody UpdateLiveAttendanceRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLiveScheduleService.updateLiveAttendance(courseId, activityId, studentId, request, getCurrentUserId())
        ));
    }
}
