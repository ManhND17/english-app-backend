package com.example.english_app.controller;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.TeacherStudentProgressResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.TeacherStudentProgressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/teacher/students")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@Tag(name = "Teacher Students", description = "Số liệu học tập chung của học viên trong lớp của giáo viên")
public class TeacherStudentController {

    private final TeacherStudentProgressService progressService;
    private final UserRepository userRepository;

    @Operation(summary = "Tiến bộ, streak, CEFR, lộ trình của học viên",
            description = "Chỉ giáo viên có học viên đang ACTIVE trong một lớp của mình, hoặc Admin. "
                    + "Không trả bài tập và điểm; những dữ liệu đó xem theo từng lớp. range: 7d, 30d (mặc định), 90d.")
    @GetMapping("/{studentId}/progress")
    public ResponseEntity<ApiResponse<TeacherStudentProgressResponse>> progress(
            @PathVariable Long studentId,
            @RequestParam(required = false) String range,
            Authentication authentication) {
        Long actorId = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException())
                .getId();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(progressService.getProgress(actorId, studentId, range)));
    }
}
