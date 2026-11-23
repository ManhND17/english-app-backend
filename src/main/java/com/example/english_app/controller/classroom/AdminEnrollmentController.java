package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.RejectEnrollmentRequest;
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
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/enrollment-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Enrollment", description = "Xét duyệt yêu cầu vào khóa học của học viên")
public class AdminEnrollmentController {

    private final EnrollmentQueryService enrollmentQueryService;
    private final EnrollmentCommandService enrollmentCommandService;
    private final UserRepository userRepository;

    private Long getCurrentAdminId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Danh sách yêu cầu vào khóa học chờ xét duyệt (hoặc lịch sử)")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<EnrollmentRequestResponse>>> listRequests(
            @RequestParam(required = false) EnrollmentRequestStatus status,
            @RequestParam(required = false) Long courseId,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentQueryService.listRequestsForAdmin(status, courseId, pageable)));
    }

    @Operation(summary = "Phê duyệt yêu cầu vào khóa học")
    @PostMapping("/{requestId}/approve")
    public ResponseEntity<ApiResponse<EnrollmentRequestResponse>> approveRequest(@PathVariable Long requestId) {
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentCommandService.approveRequest(requestId, getCurrentAdminId())));
    }

    @Operation(summary = "Từ chối yêu cầu vào khóa học (bắt buộc nhập lý do)")
    @PostMapping("/{requestId}/reject")
    public ResponseEntity<ApiResponse<EnrollmentRequestResponse>> rejectRequest(
            @PathVariable Long requestId,
            @Valid @RequestBody RejectEnrollmentRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                enrollmentCommandService.rejectRequest(requestId, getCurrentAdminId(), request)));
    }
}

