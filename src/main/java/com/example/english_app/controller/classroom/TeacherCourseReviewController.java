package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.AiDraftReviewRequest;
import com.example.english_app.dto.request.classroom.SaveCourseReviewRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.CourseReviewResponse;
import com.example.english_app.entity.enums.CourseReviewPeriodType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseReviewService;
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
@RequiredArgsConstructor
@Tag(name = "Teacher Course Reviews", description = "Quản lý nhận xét định kỳ học viên khóa học Pro Max")
public class TeacherCourseReviewController {

    private final CourseReviewService courseReviewService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Lấy các nhận xét cần làm của giáo viên (PENDING, DRAFT)",
            description = "Sắp xếp theo hạn chót (dueAt) tăng dần, kèm số ngày còn lại hoặc cờ quá hạn.")
    @GetMapping("/api/v1/teacher/reviews")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<CourseReviewResponse>>> getPendingReviews() {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.getPendingReviewsForTeacher(getCurrentUserId())
        ));
    }

    @Operation(summary = "Lấy danh sách nhận xét định kỳ theo kỳ của một khóa học Pro Max")
    @GetMapping("/api/v1/courses/{courseId}/reviews")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<CourseReviewResponse>>> getCourseReviews(
            @PathVariable Long courseId,
            @RequestParam(required = false) CourseReviewPeriodType periodType,
            @RequestParam(required = false) Integer periodIndex) {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.getReviewsForCoursePeriod(courseId, periodType, periodIndex, getCurrentUserId())
        ));
    }

    @Operation(summary = "AI tự động soạn nháp nhận xét định kỳ cho một hoặc nhiều học viên")
    @PostMapping("/api/v1/courses/{courseId}/reviews/ai-drafts")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<CourseReviewResponse>>> generateAiDrafts(
            @PathVariable Long courseId,
            @Valid @RequestBody AiDraftReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.generateAiDrafts(courseId, request, getCurrentUserId())
        ));
    }

    @Operation(summary = "Lưu nháp nhận xét định kỳ")
    @PutMapping("/api/v1/courses/{courseId}/reviews/{reviewId}")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<CourseReviewResponse>> saveReviewDraft(
            @PathVariable Long courseId,
            @PathVariable Long reviewId,
            @Valid @RequestBody SaveCourseReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.saveReviewDraft(courseId, reviewId, request, getCurrentUserId())
        ));
    }

    @Operation(summary = "Xuất bản nhận xét định kỳ cho học viên")
    @PostMapping("/api/v1/courses/{courseId}/reviews/{reviewId}/publish")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<CourseReviewResponse>> publishReview(
            @PathVariable Long courseId,
            @PathVariable Long reviewId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.publishReview(courseId, reviewId, getCurrentUserId())
        ));
    }
}
