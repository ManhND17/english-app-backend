package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.EnrollmentCommandService;
import com.example.english_app.service.classroom.EnrollmentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/student/enrollment-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Student Enrollment", description = "Yêu cầu tham gia khóa học của học viên")
public class StudentEnrollmentController {

    private final EnrollmentQueryService enrollmentQueryService;
    private final EnrollmentCommandService enrollmentCommandService;
    private final UserRepository userRepository;

    private User getCurrentStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Danh sách yêu cầu tham gia khóa học của tôi")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<EnrollmentRequestResponse>>> listMyRequests(
            @RequestParam(required = false) EnrollmentRequestStatus status,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentQueryService.listRequestsForStudent(student.getId(), status, pageable)));
    }

    @Operation(summary = "Hủy yêu cầu tham gia khóa học đang chờ duyệt")
    @DeleteMapping("/{requestId}")
    public ResponseEntity<ApiResponse<EnrollmentRequestResponse>> cancelRequest(@PathVariable Long requestId) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentCommandService.cancelRequest(student.getId(), requestId)));
    }
}

