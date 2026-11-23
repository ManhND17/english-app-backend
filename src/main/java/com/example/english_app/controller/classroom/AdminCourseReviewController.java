package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.OverdueReviewSummaryResponse;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@RequiredArgsConstructor
@Tag(name = "Admin Course Reviews", description = "Giám sát nhận xét quá hạn của giáo viên các khóa học Pro Max")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCourseReviewController {

    private final CourseReviewService courseReviewService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Xem danh sách nhận xét quá hạn của mọi khóa học",
            description = "Liệt kê các nhận xét chưa hoàn thành sau hạn 3 ngày kể từ khi kết thúc kỳ, kèm thông tin giáo viên phụ trách.")
    @GetMapping("/overdue")
    public ResponseEntity<ApiResponse<List<OverdueReviewSummaryResponse>>> getOverdueReviews() {
        return ResponseEntity.ok(ApiResponse.success(
                courseReviewService.getOverdueReviewsForAdmin(getCurrentUserId())
        ));
    }
}
