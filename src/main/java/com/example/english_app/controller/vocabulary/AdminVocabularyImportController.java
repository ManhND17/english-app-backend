package com.example.english_app.controller.vocabulary;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyImportBatchResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyImportItemResponse;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.service.vocabulary.importing.VocabularyImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin/vocabulary-imports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Vocabulary Import", description = "Nhập từ vựng hàng loạt từ nguồn dữ liệu mở")
public class AdminVocabularyImportController {

    private final VocabularyImportService importService;

    @Operation(summary = "Tải lên tệp .jsonl để nhập từ vựng", description = """
            Mỗi dòng là một từ (định dạng của tools/vocab-pipeline). Dòng lỗi được ghi lại, dòng hợp lệ được tạo phát âm \
            và lưu ở trạng thái chờ duyệt trong nền.""")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<VocabularyImportBatchResponse>> importFile(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(importService.importFile(file)));
    }

    @Operation(summary = "Danh sách các đợt nhập dữ liệu")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<VocabularyImportBatchResponse>>> list(
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(importService.listBatches(pageable)));
    }

    @Operation(summary = "Chi tiết và tiến độ một đợt nhập dữ liệu")
    @GetMapping("/{batchId}")
    public ResponseEntity<ApiResponse<VocabularyImportBatchResponse>> get(@PathVariable Long batchId) {
        return ResponseEntity.ok(ApiResponse.success(importService.getBatch(batchId)));
    }

    @Operation(summary = "Các dòng của một đợt nhập (lọc theo trạng thái để xem báo cáo lỗi)")
    @GetMapping("/{batchId}/items")
    public ResponseEntity<ApiResponse<PageResponse<VocabularyImportItemResponse>>> items(
            @PathVariable Long batchId,
            @RequestParam(required = false) VocabularyImportItemStatus status,
            @PageableDefault(size = 50, sort = "lineNo") Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(importService.listItems(batchId, status, pageable)));
    }

    @Operation(summary = "Chạy lại các dòng lỗi do dịch vụ ngoài và tiếp tục đợt nhập bị gián đoạn")
    @PostMapping("/{batchId}/retry")
    public ResponseEntity<ApiResponse<VocabularyImportBatchResponse>> retry(@PathVariable Long batchId) {
        return ResponseEntity.ok(ApiResponse.success(importService.retry(batchId)));
    }
}
