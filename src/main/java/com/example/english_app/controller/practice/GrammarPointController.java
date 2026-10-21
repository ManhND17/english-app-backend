package com.example.english_app.controller.practice;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.practice.GrammarPointResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.practice.GrammarPointService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/grammar-points")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')")
@Tag(name = "Grammar points", description = "Danh mục chủ điểm ngữ pháp dùng cho bài luyện kỹ năng")
public class GrammarPointController {

    private final GrammarPointService grammarPointService;

    @GetMapping
    @Operation(
            summary = "Lấy danh mục chủ điểm ngữ pháp đang hoạt động",
            description = "Có thể lọc theo CEFR; kết quả được sắp xếp theo trình độ và thứ tự biên soạn.")
    public ResponseEntity<ApiResponse<List<GrammarPointResponse>>> getActiveGrammarPoints(
            @Parameter(description = "Trình độ CEFR", example = "A2")
            @RequestParam(name = "cefr", required = false) CefrLevel cefrLevel) {
        return ResponseEntity.ok(ApiResponse.success(grammarPointService.activeGrammarPoints(cefrLevel)));
    }
}
