package com.example.english_app.controller.classroom;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.example.english_app.dto.request.classroom.CreateEnrollmentRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AvailableCourseResponse;
import com.example.english_app.dto.response.classroom.CourseCatalogItemResponse;
import com.example.english_app.dto.response.classroom.CourseResponse;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseCatalogService;
import com.example.english_app.service.classroom.CourseStudentService;
import com.example.english_app.service.classroom.EnrollmentCommandService;
import com.example.english_app.service.classroom.EnrollmentQueryService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RestController
@RequestMapping("/api/v1/student/courses")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
public class StudentCourseController {

    private final CourseStudentService courseStudentService;
    private final EnrollmentQueryService enrollmentQueryService;
    private final EnrollmentCommandService enrollmentCommandService;
    private final CourseCatalogService courseCatalogService;
    private final UserRepository userRepository;

    private User getCurrentStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    @Operation(summary = "Lấy danh sách khóa học tôi đang tham gia")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<CourseResponse>>> getMyCourses(
            @PageableDefault(sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(
                ApiResponse.success(courseStudentService.getCoursesByStudent(student.getId(), pageable)));
    }

    @Operation(summary = "Danh sách khóa học phù hợp để xin tham gia",
            description = "Lọc theo gói hiện tại, trình độ CEFR (±1 bậc), trạng thái mở đăng ký hoặc đang học trong hạn, "
                    + "trả kèm số chỗ trống và trạng thái yêu cầu của học viên.")
    @GetMapping("/available")
    public ResponseEntity<ApiResponse<List<AvailableCourseResponse>>> getAvailableCourses() {
        User student = getCurrentStudent();
        return ResponseEntity.ok(
                ApiResponse.success(enrollmentQueryService.getAvailableCoursesForStudent(student.getId())));
    }

    @Operation(summary = "Khám phá khóa học (quảng bá cho mọi gói, kể cả BASIC)",
            description = "Danh sách khóa học đang/sắp mở đăng ký, khóa nổi bật lên đầu. Mỗi khóa có `cta.action` do "
                    + "backend quyết định: REQUEST_ENROLLMENT (gọi POST enrollment-requests), VIEW_REQUEST, "
                    + "UPGRADE_PLAN (mở màn hình gói), NOT_AVAILABLE (nút vô hiệu). Chỉ là dữ liệu giới thiệu, "
                    + "không cấp quyền học; quyền vẫn được kiểm tra khi đăng ký. size tối đa 20.")
    @GetMapping("/catalog")
    public ResponseEntity<ApiResponse<PageResponse<CourseCatalogItemResponse>>> getCatalog(
            @PageableDefault(size = 10) Pageable pageable) {
        User student = getCurrentStudent();
        Pageable bounded = org.springframework.data.domain.PageRequest.of(
                pageable.getPageNumber(), Math.min(pageable.getPageSize(), 20));
        return ResponseEntity.ok(ApiResponse.success(courseCatalogService.getCatalog(student.getId(), bounded)));
    }

    @Operation(summary = "Gửi yêu cầu xin tham gia khóa học")
    @PostMapping("/{courseId}/enrollment-requests")
    public ResponseEntity<ApiResponse<EnrollmentRequestResponse>> requestEnrollment(
            @PathVariable Long courseId,
            @Valid @RequestBody(required = false) CreateEnrollmentRequest request) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentCommandService.createRequest(student.getId(), courseId, request)));
    }

    @Operation(summary = "Xem một khóa học tôi đang học",
            description = "Cùng dữ liệu với một phần tử của danh sách; dùng khi mở khóa học từ thông báo (route COURSE). "
                    + "9001 khóa học không tồn tại, 9007 không (còn) trong khóa học, 9008 khóa học ngừng hoạt động, 9013 gói không đủ.")
    @GetMapping("/{courseId}")
    public ResponseEntity<ApiResponse<CourseResponse>> getMyCourse(@PathVariable Long courseId) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(
                ApiResponse.success(courseStudentService.getCourseForStudent(student.getId(), courseId)));
    }
}
