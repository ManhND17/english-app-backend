package com.example.english_app.controller.speaking;

import com.example.english_app.entity.enums.CefrLevel;

import com.example.english_app.dto.request.ScenarioRejectRequest;
import com.example.english_app.dto.request.SpeakingScenarioRequest;
import com.example.english_app.entity.enums.ScenarioReviewStatus;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SpeakingScenarioResponse;
import com.example.english_app.service.speaking.SpeakingScenarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/speaking-scenarios")
@RequiredArgsConstructor
@Tag(name = "Speaking Scenarios", description = "API quản lý kịch bản giao tiếp")
public class SpeakingScenarioController {

    private final SpeakingScenarioService speakingScenarioService;

    @Operation(summary = "Lấy danh sách kịch bản giao tiếp (có lọc và phân trang)")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<SpeakingScenarioResponse>>> getScenarios(
            @Parameter(description = "Admin/teacher: true để xem kịch bản do người học tự tạo (kiểm duyệt)")
            @RequestParam(required = false) Boolean custom,
            @Parameter(description = "Admin/teacher: lọc theo trạng thái duyệt (PENDING, APPROVED, REJECTED)")
            @RequestParam(required = false) ScenarioReviewStatus reviewStatus,
            @RequestParam(required = false) Integer id,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Short topicId,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) CefrLevel cefrLevel,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.success(speakingScenarioService.filterScenarios(custom, reviewStatus, id, title, topicId, isActive, cefrLevel,
                        pageable)));
    }

    @Operation(summary = "Lấy thông tin chi tiết một kịch bản giao tiếp theo ID")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SpeakingScenarioResponse>> getScenarioById(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(speakingScenarioService.getScenarioById(id)));
    }

    @Operation(summary = "Tạo mới một kịch bản giao tiếp")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<SpeakingScenarioResponse>> createScenario(
            @Valid @RequestBody SpeakingScenarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(speakingScenarioService.create(request), "Tạo kịch bản thành công"));
    }

    @Operation(summary = "Cập nhật thông tin kịch bản giao tiếp")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<SpeakingScenarioResponse>> updateScenario(@PathVariable Integer id,
            @Valid @RequestBody SpeakingScenarioRequest request) {
        return ResponseEntity
                .ok(ApiResponse.success(speakingScenarioService.update(id, request), "Cập nhật kịch bản thành công"));
    }

    @Operation(summary = "Xóa một kịch bản giao tiếp chưa được sử dụng (giáo viên chỉ xóa kịch bản của mình)")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<Void>> deleteScenario(@PathVariable Integer id) {
        speakingScenarioService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Xóa kịch bản thành công"));
    }

    @Operation(summary = "Duyệt kịch bản giáo viên gửi để công bố cho học viên")
    @PatchMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SpeakingScenarioResponse>> approveScenario(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(speakingScenarioService.approve(id), "Đã duyệt kịch bản"));
    }

    @Operation(summary = "Từ chối kịch bản giáo viên gửi, kèm lý do")
    @PatchMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<SpeakingScenarioResponse>> rejectScenario(@PathVariable Integer id,
            @Valid @RequestBody ScenarioRejectRequest request) {
        return ResponseEntity.ok(ApiResponse.success(speakingScenarioService.reject(id, request.note()),
                "Đã từ chối kịch bản"));
    }

    @Operation(summary = "Kích hoạt (Mở) một kịch bản giao tiếp")
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<Void>> activateScenario(@PathVariable Integer id) {
        speakingScenarioService.activate(id);
        return ResponseEntity.ok(ApiResponse.success("Kích hoạt kịch bản thành công"));
    }

    @Operation(summary = "Vô hiệu hóa (Tắt) một kịch bản giao tiếp")
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<Void>> deactivateScenario(@PathVariable Integer id) {
        speakingScenarioService.deactivate(id);
        return ResponseEntity.ok(ApiResponse.success("Vô hiệu hóa kịch bản thành công"));
    }
}
