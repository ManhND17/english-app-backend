package com.example.english_app.controller.storage;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.ImageUploadResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.ImageUploadService;
import com.example.english_app.util.EmailUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Image Upload", description = "Dịch vụ tải ảnh dùng chung cho hệ thống")
public class ImageUploadController {
    private final ImageUploadService imageUploadService;
    private final UserRepository userRepository;

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Tải ảnh lên", description = "Nhận multipart field `file`, chỉ hỗ trợ ảnh tối đa 5 MB.")
    public ResponseEntity<ApiResponse<ImageUploadResponse>> uploadImage(
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        Long ownerId = resolveUserId(authentication);
        String url = imageUploadService.uploadImage(file, ownerId);
        return ResponseEntity.ok(ApiResponse.success(new ImageUploadResponse(url)));
    }

    private Long resolveUserId(Authentication authentication) {
        if (authentication == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Number userId = jwt.getClaim("userId");
            if (userId != null) {
                return userId.longValue();
            }
        }
        String email = EmailUtils.normalize(authentication.getName());
        if (email == null || email.isBlank()) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return userRepository.findByEmail(email)
                .filter(user -> user.getDeletedAt() == null)
                .map(User::getId)
                .orElseThrow(ErrorCode.UNAUTHORIZED::toException);
    }
}
