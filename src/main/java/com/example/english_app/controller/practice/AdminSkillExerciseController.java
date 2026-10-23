package com.example.english_app.controller.practice;

import com.example.english_app.dto.request.practice.SkillExerciseGenerateRequest;
import com.example.english_app.dto.request.practice.SkillExerciseUpsertRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.AdminSkillExerciseSummaryResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.service.practice.SkillExerciseAdminService;
import com.example.english_app.service.practice.SkillExerciseGenerationService;
import com.example.english_app.service.practice.ListeningAudioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/skill-exercises")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'TEACHER')")
@Tag(name = "Admin Skill Exercises", description = "Biên soạn, duyệt và quản lý phiên bản bài Đọc, Nghe, Ngữ pháp. "
        + "Giáo viên tạo, sửa, xóa bản nháp của mình; chỉ Admin xuất bản hoặc ẩn")
public class AdminSkillExerciseController {

    private final SkillExerciseAdminService adminService;
    private final SkillExerciseGenerationService generationService;
    private final ListeningAudioService listeningAudioService;

    @GetMapping
    @Operation(summary = "Danh sách bài luyện cho Admin")
    public ResponseEntity<ApiResponse<PageResponse<AdminSkillExerciseSummaryResponse>>> list(
            @RequestParam(required = false) PracticeSkill skill,
            @RequestParam(required = false) CefrLevel cefrLevel,
            @RequestParam(required = false) ExerciseStatus status,
            @RequestParam(required = false) Short topicId,
            @RequestParam(required = false) Short grammarPointId,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(adminService.list(
                skill, cefrLevel, status, topicId, grammarPointId, keyword, pageable)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết bài luyện, câu hỏi và trạng thái kiểm tra trước xuất bản")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(adminService.get(id)));
    }

    @PostMapping
    @Operation(summary = "Admin hoặc giáo viên tạo thủ công một bản nháp")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> create(
            @Valid @RequestBody SkillExerciseUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(adminService.create(request), "Đã tạo bản nháp bài luyện"));
    }

    @PostMapping("/generate")
    @Operation(summary = "Sinh song song 1–3 bản nháp bằng Gemini; mỗi bài sai được sửa tự động một lần")
    public ResponseEntity<ApiResponse<SkillExerciseGenerationResponse>> generate(
            @Valid @RequestBody SkillExerciseGenerateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(generationService.generate(request),
                "Đã hoàn tất sinh bản nháp bài luyện"));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa bản nháp; nếu bài đã xuất bản thì tạo phiên bản nháp kế tiếp (chỉ Admin). "
            + "Giáo viên chỉ sửa được bản nháp do mình tạo")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody SkillExerciseUpsertRequest request) {
        return ResponseEntity.ok(ApiResponse.success(adminService.update(id, request), "Đã lưu bài luyện"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa một bản nháp chưa xuất bản; giáo viên chỉ xóa được bản nháp của mình")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        adminService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa bản nháp bài luyện"));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Kiểm tra nghiêm ngặt và xuất bản; bản trước được archive trong cùng transaction")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> publish(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(adminService.publish(id), "Đã xuất bản bài luyện"));
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Ẩn một bài đã xuất bản")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> archive(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(adminService.archive(id), "Đã ẩn bài luyện"));
    }

    @PostMapping("/{id}/audio")
    @Operation(summary = "Sinh hoặc sinh lại audio Azure TTS cho một bản nháp bài Nghe")
    public ResponseEntity<ApiResponse<AdminSkillExerciseResponse>> generateAudio(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                listeningAudioService.generate(id), "Đã sinh audio bài Nghe"));
    }
}
