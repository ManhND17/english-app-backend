package com.example.english_app.controller.user;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.example.english_app.dto.request.AdminResetPasswordRequest;
import com.example.english_app.dto.request.UserCreateRequest;
import com.example.english_app.dto.request.UserUpdateRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.UserResponse;
import com.example.english_app.dto.response.UserStatsResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.user.AdminUserService;
import com.example.english_app.util.EmailUtils;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;
    private final UserRepository userRepository;

    @Operation(summary = "Lấy danh sách user")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<UserResponse>>> getUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean isActive,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(
                ApiResponse.success(adminUserService.getUsers(keyword, role, isActive, pageable)));
    }

    @Operation(summary = "Thống kê số lượng user theo vai trò và trạng thái")
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<UserStatsResponse>> getStats() {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.getStats()));
    }

    @Operation(summary = "Đặt lại mật khẩu cho user",
            description = "Admin tự nhập mật khẩu mới và gửi cho người dùng; mọi phiên đăng nhập cũ bị thu hồi. "
                    + "Chặn khi tự đặt cho mình (2011) hoặc tài khoản Google (3002)")
    @PostMapping("/{id}/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable Long id,
            @Valid @RequestBody AdminResetPasswordRequest request,
            Authentication authentication) {
        adminUserService.resetPassword(id, request.getNewPassword(), getActorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(summary = "Tạo mới user")
    @PostMapping
    public ResponseEntity<ApiResponse<UserResponse>> create(@Valid @RequestBody UserCreateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.create(request)));
    }

    @Operation(summary = "Cập nhật user")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UserUpdateRequest request,
            Authentication authentication) {
        Long actorId = getActorId(authentication);
        return ResponseEntity.ok(ApiResponse.success(adminUserService.updateUser(id, request, actorId)));
    }

    @Operation(summary = "Kích hoạt user")
    @PatchMapping("/{id}/activate")
    public ResponseEntity<ApiResponse<UserResponse>> activate(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(adminUserService.activate(id)));
    }

    @Operation(summary = "Hủy kích hoạt user")
    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<ApiResponse<UserResponse>> deactivate(@PathVariable Long id, Authentication authentication) {
        Long actorId = getActorId(authentication);
        return ResponseEntity.ok(ApiResponse.success(adminUserService.deactivate(id, actorId)));
    }

    @Operation(summary = "Xóa vĩnh viễn user",
            description = "Xóa hẳn tài khoản và toàn bộ dữ liệu của tài khoản, không khôi phục được. "
                    + "Chặn khi tự xóa mình (2005) hoặc giáo viên còn khóa học, bài tập, tài liệu (2006)")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id, Authentication authentication) {
        Long actorId = getActorId(authentication);
        adminUserService.deleteUser(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    private Long getActorId(Authentication authentication) {
        if (authentication == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Number userId = jwt.getClaim("userId");
            if (userId != null) {
                return userId.longValue();
            }
        }
        return userRepository.findByEmail(EmailUtils.normalize(authentication.getName()))
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException)
                .getId();
    }
}
