package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseWeekService;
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
@RequestMapping("/api/v1/student/courses/{courseId}/weeks")
@RequiredArgsConstructor
@Tag(name = "Student Course Weeks", description = "Lộ trình tuần của khóa học dành cho học viên")
@PreAuthorize("hasRole('STUDENT')")
public class StudentCourseWeekController {

    private final CourseWeekService courseWeekService;
    private final UserRepository userRepository;

    private Long getCurrentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Lộ trình các tuần của khóa học tôi đang học (kèm hoạt động)",
            description = "Chỉ các tuần đã xuất bản. Mỗi hoạt động có `hasAssignment`, `assignmentId` (chỉ khi bài đã mở) và "
                    + "`effectiveDeadlineAt` đã tính gia hạn cá nhân. `liveMeetingUrl` luôn null: link phòng học chỉ nhận qua "
                    + "POST .../activities/{activityId}/join-live. 9007 chưa/không còn trong khóa, 9013 gói không đủ.")
    @GetMapping
    public ResponseEntity<ApiResponse<List<CourseWeekDetailResponse>>> getWeeks(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(
                courseWeekService.getPublishedWeekDetailsForStudent(courseId, getCurrentUserId())));
    }
}
