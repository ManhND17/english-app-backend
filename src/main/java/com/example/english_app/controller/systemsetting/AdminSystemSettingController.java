package com.example.english_app.controller.systemsetting;

import com.example.english_app.dto.request.systemsetting.UpdateSystemSettingRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.systemsetting.SystemSettingAuditResponse;
import com.example.english_app.dto.response.systemsetting.SystemSettingResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.dto.response.systemsetting.AlgorithmParametersResponse;
import com.example.english_app.service.systemsetting.SettingGroup;
import com.example.english_app.service.systemsetting.AlgorithmParametersService;
import com.example.english_app.service.systemsetting.SystemSettingService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin System Settings", description = "Cấu hình công thức XP và mục tiêu học tập")
public class AdminSystemSettingController {

    private final SystemSettingService systemSettingService;
    private final AlgorithmParametersService algorithmParametersService;
    private final UserRepository userRepository;

    @Operation(summary = "Danh sách các nhóm cấu hình, giá trị hiện tại và giá trị mặc định")
    @GetMapping
    public ResponseEntity<ApiResponse<List<SystemSettingResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(systemSettingService.list()));
    }

    @Operation(summary = "Tham số thuật toán học (SM-2, placement, adaptive): chỉ xem, không chỉnh sửa được")
    @GetMapping("/algorithms")
    public ResponseEntity<ApiResponse<AlgorithmParametersResponse>> algorithms() {
        return ResponseEntity.ok(ApiResponse.success(algorithmParametersService.parameters()));
    }

    @Operation(summary = "Lịch sử thay đổi cấu hình, lọc theo nhóm (tuỳ chọn)")
    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PageResponse<SystemSettingAuditResponse>>> history(
            @RequestParam(required = false) String group,
            @PageableDefault(size = 20, sort = "changedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        SettingGroup settingGroup = group == null ? null : systemSettingService.requireGroup(group);
        return ResponseEntity.ok(ApiResponse.success(systemSettingService.history(settingGroup, pageable)));
    }

    @Operation(summary = "Cập nhật một nhóm cấu hình (kiểm tra phiên bản để tránh ghi đè)")
    @PutMapping("/{group}")
    public ResponseEntity<ApiResponse<SystemSettingResponse>> update(
            @PathVariable String group,
            @Valid @RequestBody UpdateSystemSettingRequest request) {
        SystemSettingResponse response = systemSettingService.update(
                systemSettingService.requireGroup(group), request.getValue(), request.getVersion(), currentUserId());
        return ResponseEntity.ok(ApiResponse.success(response, "Đã lưu cấu hình"));
    }

    @Operation(summary = "Khôi phục một nhóm cấu hình về mặc định")
    @DeleteMapping("/{group}")
    public ResponseEntity<ApiResponse<SystemSettingResponse>> reset(@PathVariable String group) {
        SystemSettingResponse response = systemSettingService.reset(systemSettingService.requireGroup(group), currentUserId());
        return ResponseEntity.ok(ApiResponse.success(response, "Đã khôi phục cấu hình mặc định"));
    }

    private Long currentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).map(User::getId).orElse(null);
    }
}
