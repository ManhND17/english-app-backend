package com.example.english_app.controller.content;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.content.ContentSourceResponse;
import com.example.english_app.service.content.ContentSourceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/content-sources")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Content Sources", description = "Nguồn dữ liệu học liệu và giấy phép")
public class ContentSourceController {

    private final ContentSourceService contentSourceService;

    @Operation(summary = "Danh sách nguồn dữ liệu và thông tin ghi nguồn theo giấy phép")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ContentSourceResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.success(contentSourceService.activeSources()));
    }
}
