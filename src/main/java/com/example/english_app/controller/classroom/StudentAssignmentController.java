package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.AssignmentSubmissionRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AssignmentResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionDetailResponse;
import com.example.english_app.dto.response.classroom.AssignmentSubmissionResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.AssignmentService;
import com.example.english_app.service.classroom.AssignmentSubmissionService;
import com.example.english_app.service.classroom.VocabularyAssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/student/courses/{courseId}/assignments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Student Assignment", description = "Student Assignment API")
public class StudentAssignmentController {

    private final AssignmentService assignmentService;
    private final AssignmentSubmissionService submissionService;
    private final VocabularyAssignmentService vocabularyAssignmentService;
    private final com.example.english_app.service.classroom.AssignmentExtensionService extensionService;
    private final UserRepository userRepository;

    private User getCurrentStudent() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    @Operation(summary = "Lấy danh sách bài tập trong khoá học")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AssignmentResponse>>> getAssignments(
            @PathVariable Long courseId,
            @RequestParam(required = false) String keyword,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        // Tái sử dụng hàm của AssignmentService
        return ResponseEntity
                .ok(ApiResponse.success(assignmentService.getAssignmentsForStudent(
                        getCurrentStudent().getId(), courseId, keyword, pageable)));
    }

    @Operation(summary = "Danh sách từ của bài tập từ vựng",
            description = "Trạng thái từng từ so với lúc giao bài, tiến độ X/Y, từ tiếp theo, đã nộp được chưa")
    @GetMapping("/{assignmentId}/vocabulary-progress")
    public ResponseEntity<ApiResponse<WordListResponse>> getVocabularyProgress(
            @PathVariable Long courseId,
            @PathVariable Long assignmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                vocabularyAssignmentService.studentProgress(getCurrentStudent().getId(), courseId, assignmentId)));
    }

    @Operation(summary = "Xem bài nộp của chính học viên", description = "Trạng thái, kết quả bài làm; điểm và nhận xét chỉ có khi đã GRADED. 404 (9006) nếu chưa nộp")
    @GetMapping("/{assignmentId}/my-submission")
    public ResponseEntity<ApiResponse<AssignmentSubmissionDetailResponse>> getMySubmission(
            @PathVariable Long courseId,
            @PathVariable Long assignmentId) {
        return ResponseEntity.ok(ApiResponse.success(
                submissionService.getMySubmission(getCurrentStudent().getId(), courseId, assignmentId)));
    }

    @Operation(summary = "Nộp kết quả bài tập")
    @PostMapping("/{assignmentId}/submit")
    public ResponseEntity<ApiResponse<AssignmentSubmissionResponse>> submitAssignment(
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @Valid @RequestBody(required = false) AssignmentSubmissionRequest request) {
        User student = getCurrentStudent();
        return ResponseEntity
                .ok(ApiResponse.success(submissionService.submitAssignment(
                        student.getId(), courseId, assignmentId, request)));
    }

    @Operation(summary = "Xin gia hạn nộp bài tập cá nhân")
    @PostMapping("/{assignmentId}/extension")
    public ResponseEntity<ApiResponse<com.example.english_app.dto.response.classroom.AssignmentExtensionResponse>> requestExtension(
            @PathVariable Long courseId,
            @PathVariable Long assignmentId,
            @Valid @RequestBody com.example.english_app.dto.request.classroom.RequestAssignmentExtensionRequest request) {
        User student = getCurrentStudent();
        return ResponseEntity.ok(ApiResponse.success(
                extensionService.requestExtension(student.getId(), courseId, assignmentId, request)));
    }
}
