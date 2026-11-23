package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.CourseReviewResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/student/courses")
@RequiredArgsConstructor
@Tag(name = "Student Course Reviews", description = "Xem nhận xét định kỳ từ giáo viên cho học viên khóa học Pro Max")
@PreAuthorize("hasRole('STUDENT')")
public class StudentCourseReviewController {

    private final CourseReviewService courseReviewService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Xem danh sách nhận xét định kỳ đã gửi của khóa học",
            description = "Chỉ trả về các nhận xét đã được giáo viên chính thức xuất bản (PUBLISHED). Cựu học viên khóa học đã kết thúc vẫn có thể xem lại.")
    @GetMapping("/{courseId}/reviews")
    public ResponseEntity<ApiResponse<List<CourseReviewResponse>>> getMyReviews(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.getStudentReviews(courseId, getCurrentUserId())
        ));
    }
}
