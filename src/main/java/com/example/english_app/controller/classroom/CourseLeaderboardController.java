package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.CourseLeaderboardResponse;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;
import com.example.english_app.entity.enums.CourseLeaderboardPeriod;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseLeaderboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Course Leaderboard", description = "Bảng xếp hạng khóa học theo tuần và toàn khóa")
public class CourseLeaderboardController {

    private final CourseLeaderboardService courseLeaderboardService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElse(null);
    }

    @Operation(summary = "Lấy bảng xếp hạng khóa học cho học viên",
            description = "Xếp hạng học viên theo thứ tự ưu tiên: Số bài đã nộp -> Điểm trung bình -> Thời gian học -> Hoàn thành sớm hơn. Cựu học viên được xem lại khi khóa học kết thúc.")
    @GetMapping("/api/v1/student/courses/{courseId}/leaderboard")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<CourseLeaderboardResponse>> getStudentLeaderboard(
            @PathVariable Long courseId,
            @RequestParam(required = false, defaultValue = "COURSE_POINTS") CourseLeaderboardMetric metric,
            @RequestParam(required = false, defaultValue = "COURSE") CourseLeaderboardPeriod period,
            @RequestParam(required = false) Long weekId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLeaderboardService.getLeaderboard(courseId, metric, period, weekId, getCurrentUserId())
        ));
    }

    @Operation(summary = "Lấy bảng xếp hạng khóa học cho giáo viên và quản trị viên",
            description = "Xem toàn bộ học viên kèm đầy đủ họ tên, điểm số, số bài nộp và thời gian học.")
    @GetMapping("/api/v1/courses/{courseId}/leaderboard")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN', 'STUDENT')")
    public ResponseEntity<ApiResponse<CourseLeaderboardResponse>> getCourseLeaderboard(
            @PathVariable Long courseId,
            @RequestParam(required = false, defaultValue = "COURSE_POINTS") CourseLeaderboardMetric metric,
            @RequestParam(required = false, defaultValue = "COURSE") CourseLeaderboardPeriod period,
            @RequestParam(required = false) Long weekId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseLeaderboardService.getLeaderboard(courseId, metric, period, weekId, getCurrentUserId())
        ));
    }
}
