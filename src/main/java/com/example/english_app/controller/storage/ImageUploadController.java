package com.example.english_app.controller.storage;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.security.core.Authentication;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.ImageUploadResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.ImageUploadService;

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
        Long ownerId = authentication != null
                ? userRepository.findByEmail(authentication.getName()).map(User::getId).orElse(null)
                : null;
        String url = imageUploadService.uploadImage(file, ownerId);
        return ResponseEntity.ok(ApiResponse.success(new ImageUploadResponse(url)));
    }
}
