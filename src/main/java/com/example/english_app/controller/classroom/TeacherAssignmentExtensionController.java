package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.RejectAssignmentExtensionRequest;
import com.example.english_app.dto.request.classroom.TeacherGrantExtensionRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentExtensionResponse;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.AssignmentExtensionService;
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
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/teacher/courses/{courseId}")
@RequiredArgsConstructor
@PreAuthorize("hasRole('TEACHER')")
@Tag(name = "Teacher Assignment Extension", description = "Quản lý gia hạn nộp bài cá nhân của giáo viên")
public class TeacherAssignmentExtensionController {

    private final AssignmentExtensionService extensionService;
    private final UserRepository userRepository;

    private Long getCurrentTeacherId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    @Operation(summary = "Danh sách yêu cầu gia hạn nộp bài của khóa học")
    @GetMapping("/extensions")
    public ResponseEntity<ApiResponse<PageResponse<AssignmentExtensionResponse>>> listExtensions(
            @PathVariable Long courseId,
            @RequestParam(required = false) Long assignmentId,
            @RequestParam(required = false) AssignmentExtensionStatus status,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                extensionService.listExtensionsForTeacher(getCurrentTeacherId(), courseId, assignmentId, status, pageable)));
    }

    @Operation(summary = "Phê duyệt yêu cầu gia hạn nộp bài")
    @PostMapping("/extensions/{extensionId}/approve")
    public ResponseEntity<ApiResponse<AssignmentExtensionResponse>> approveExtension(
            @PathVariable Long courseId,
            @PathVariable Long extensionId) {
        return ResponseEntity.ok(ApiResponse.success(
                extensionService.approveExtension(getCurrentTeacherId(), courseId, extensionId)));
    }

    @Operation(summary = "Từ chối yêu cầu gia hạn nộp bài")
    @PostMapping("/extensions/{extensionId}/reject")
    public ResponseEntity<ApiResponse<AssignmentExtensionResponse>> rejectExtension(
            @PathVariable Long courseId,
            @PathVariable Long extensionId,
            @Valid @RequestBody(required = false) RejectAssignmentExtensionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                extensionService.rejectExtension(getCurrentTeacherId(), courseId, extensionId, request)));
    }

    @Operation(summary = "Giáo viên chủ động gia hạn nộp bài cho một học viên")
    @PutMapping("/assignments/{assignmentId}/extensions/{studentId}")
    public ResponseEntity<ApiResponse<AssignmentExtensionResponse>> grantExtension(
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @PathVariable Long studentId,
            @Valid @RequestBody TeacherGrantExtensionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                extensionService.grantExtensionByTeacher(getCurrentTeacherId(), courseId, assignmentId, studentId, request)));
    }
}

