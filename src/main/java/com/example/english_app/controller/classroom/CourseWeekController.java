package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.CopyCourseWeekRequest;
import com.example.english_app.dto.request.classroom.CourseWeekActivityRequest;
import com.example.english_app.dto.request.classroom.CreateCourseWeekRequest;
import com.example.english_app.dto.request.classroom.MoveCourseWeekActivityRequest;
import com.example.english_app.dto.request.classroom.ReorderCourseWeeksRequest;
import com.example.english_app.dto.request.classroom.SuggestCourseWeekRequest;
import com.example.english_app.dto.request.classroom.UpdateCourseWeekRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.dto.response.classroom.CourseWeekProgressResponse;
import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseActivityService;
import com.example.english_app.service.classroom.CourseWeekProgressService;
import com.example.english_app.service.classroom.CourseWeekPublishService;
import com.example.english_app.service.classroom.CourseWeekService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/courses/{courseId}/weeks")
// Planning is for the course's teacher and admins (the services check ownership); students read weeks elsewhere.
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Course Weeks", description = "Lộ trình tuần và hoạt động ngày của khóa học")
public class CourseWeekController {

    private final CourseWeekService courseWeekService;
    private final CourseActivityService courseActivityService;
    private final CourseWeekPublishService courseWeekPublishService;
    private final CourseWeekProgressService courseWeekProgressService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    @Operation(summary = "Lấy danh sách các tuần học của khóa học")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CourseWeekResponse>>> getWeeks(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.getWeeks(courseId, getCurrentUserId())));
    }

    @Operation(summary = "Lấy toàn bộ lộ trình các tuần kèm danh sách hoạt động")
    @GetMapping("/details")
    public ResponseEntity<ApiResponse<List<CourseWeekDetailResponse>>> getWeekDetails(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.getWeekDetails(courseId, getCurrentUserId())));
    }

    @Operation(summary = "Sắp xếp lại thứ tự các tuần học (kéo thả)")
    @PutMapping("/reorder")
    public ResponseEntity<ApiResponse<List<CourseWeekResponse>>> reorderWeeks(
            @PathVariable Long courseId,
            @Valid @RequestBody ReorderCourseWeeksRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.reorderWeeks(courseId, request, getCurrentUserId())));
    }

    @Operation(summary = "Chi tiết một tuần học kèm các hoạt động ngày")
    @GetMapping("/{weekId}")
    public ResponseEntity<ApiResponse<CourseWeekDetailResponse>> getWeekDetail(
            @PathVariable Long courseId,
            @PathVariable Long weekId) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.getWeekDetail(courseId, weekId, getCurrentUserId())));
    }

    @Operation(summary = "Tạo mới một tuần học (DRAFT)")
    @PostMapping
    public ResponseEntity<ApiResponse<CourseWeekResponse>> createWeek(
            @PathVariable Long courseId,
            @Valid @RequestBody CreateCourseWeekRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.createWeek(courseId, request, getCurrentUserId())));
    }

    @Operation(summary = "Cập nhật thông tin tuần học")
    @PutMapping("/{weekId}")
    public ResponseEntity<ApiResponse<CourseWeekResponse>> updateWeek(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @Valid @RequestBody UpdateCourseWeekRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.updateWeek(courseId, weekId, request, getCurrentUserId())));
    }

    @Operation(summary = "Xóa một tuần học (khi chưa có bài nộp)")
    @DeleteMapping("/{weekId}")
    public ResponseEntity<ApiResponse<Void>> deleteWeek(
            @PathVariable Long courseId,
            @PathVariable Long weekId) {
        courseWeekService.deleteWeek(courseId, weekId, getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(summary = "Thêm hoạt động học vào một ngày trong tuần")
    @PostMapping("/{weekId}/activities")
    public ResponseEntity<ApiResponse<CourseWeekActivityResponse>> addActivity(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @Valid @RequestBody CourseWeekActivityRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseActivityService.addActivity(courseId, weekId, request, getCurrentUserId())));
    }

    @Operation(summary = "Cập nhật hoạt động học của ngày")
    @PutMapping("/{weekId}/activities/{activityId}")
    public ResponseEntity<ApiResponse<CourseWeekActivityResponse>> updateActivity(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @PathVariable Long activityId,
            @Valid @RequestBody CourseWeekActivityRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseActivityService.updateActivity(courseId, weekId, activityId, request, getCurrentUserId())));
    }

    @Operation(summary = "Di chuyển hoạt động sang tuần/ngày khác hoặc thay đổi thứ tự")
    @PutMapping("/{weekId}/activities/{activityId}/move")
    public ResponseEntity<ApiResponse<CourseWeekActivityResponse>> moveActivity(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @PathVariable Long activityId,
            @Valid @RequestBody MoveCourseWeekActivityRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseActivityService.moveActivity(courseId, weekId, activityId, request, getCurrentUserId())));
    }

    @Operation(summary = "Xóa hoạt động học của ngày")
    @DeleteMapping("/{weekId}/activities/{activityId}")
    public ResponseEntity<ApiResponse<Void>> deleteActivity(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @PathVariable Long activityId) {
        courseActivityService.deleteActivity(courseId, weekId, activityId, getCurrentUserId());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(summary = "Xuất bản tuần học và tự động sinh bài tập hàng ngày")
    @PostMapping("/{weekId}/publish")
    public ResponseEntity<ApiResponse<CourseWeekResponse>> publishWeek(
            @PathVariable Long courseId,
            @PathVariable Long weekId) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekPublishService.publishWeek(courseId, weekId, getCurrentUserId())));
    }

    @Operation(summary = "Xem ma trận tiến độ học viên x hoạt động của tuần")
    @GetMapping("/{weekId}/progress")
    public ResponseEntity<ApiResponse<CourseWeekProgressResponse>> getWeekProgress(
            @PathVariable Long courseId,
            @PathVariable Long weekId) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekProgressService.getWeekProgress(courseId, weekId, getCurrentUserId())));
    }

    @Operation(summary = "Gợi ý một tuần học theo chuẩn CEFR và chủ đề")
    @PostMapping("/suggest")
    public ResponseEntity<ApiResponse<CourseWeekDetailResponse>> suggestWeek(
            @PathVariable Long courseId,
            @Valid @RequestBody SuggestCourseWeekRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.suggestWeek(courseId, request, getCurrentUserId())));
    }

    @Operation(summary = "Sao chép tuần học sang tuần khác hoặc khóa học khác")
    @PostMapping("/{weekId}/copy")
    public ResponseEntity<ApiResponse<CourseWeekDetailResponse>> copyWeek(
            @PathVariable Long courseId,
            @PathVariable Long weekId,
            @Valid @RequestBody CopyCourseWeekRequest request) {
        return ResponseEntity.ok(ApiResponse.success(courseWeekService.copyWeek(courseId, weekId, request, getCurrentUserId())));
    }
}

