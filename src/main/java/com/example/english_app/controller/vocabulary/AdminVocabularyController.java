package com.example.english_app.controller.vocabulary;

import com.example.english_app.dto.request.vocabulary.VocabularyApproveRequest;
import com.example.english_app.dto.request.vocabulary.VocabularyBulkReviewRequest;
import com.example.english_app.dto.request.vocabulary.VocabularyRejectRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyBulkReviewResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.vocabulary.VocabularyGenerationService;
import com.example.english_app.service.vocabulary.VocabularyModerationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/vocabularies")
@RequiredArgsConstructor
@Validated
@Tag(name = "Admin Vocabulary", description = "API for managing vocabularies")
public class AdminVocabularyController {

    private final VocabularyGenerationService vocabularyGenerationService;
    private final VocabularyModerationService moderationService;

    @Operation(summary = "Generate vocabulary", description = """
            Sinh nội dung, ảnh và phát âm bằng AI rồi lưu từ ở trạng thái DRAFT. Trả về khi cả ảnh và audio đã có \
            link Cloudinary.""")
    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<VocabularyResponse> generateVocabulary(
            @RequestParam
            @NotBlank(message = "Không được để trống từ vựng")
            @Size(max = 100, message = "Từ vựng tối đa 100 ký tự")
            @Pattern(regexp = "[\\p{L} '\\-.]+", message = "Từ vựng chỉ gồm chữ cái, khoảng trắng, ', - và .")
            String word,
            @RequestParam Short topicId,
            @RequestParam CefrLevel cefr) {
        return ResponseEntity.ok(vocabularyGenerationService.generate(word, topicId, cefr));
    }

    @Operation(summary = "Duyệt và xuất bản từ vựng đang chờ duyệt",
            description = "Người soạn hoặc sửa từ lần cuối không được tự duyệt (khi bật vocabulary.review.require-distinct-approver).")
    @PostMapping("/{vocabularyId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VocabularyResponse>> approve(
            @PathVariable Long vocabularyId,
            @Valid @RequestBody(required = false) VocabularyApproveRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                moderationService.approve(vocabularyId, request != null ? request.note() : null)));
    }

    @Operation(summary = "Từ chối từ vựng đang chờ duyệt kèm lý do")
    @PostMapping("/{vocabularyId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VocabularyResponse>> reject(
            @PathVariable Long vocabularyId,
            @Valid @RequestBody VocabularyRejectRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderationService.reject(vocabularyId, request.reason())));
    }

    @Operation(summary = "Duyệt hoặc từ chối hàng loạt", description = """
            Duyệt hàng loạt chỉ áp dụng cho từ không có cờ chất lượng, và với từ nhập hàng loạt thì đợt nhập phải được             duyệt tay đủ số từ mẫu trước. Một từ không hợp lệ làm cả yêu cầu bị từ chối.""")
    @PostMapping("/bulk-review")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<VocabularyBulkReviewResponse>> bulkReview(
            @Valid @RequestBody VocabularyBulkReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(moderationService.bulkReview(request)));
    }
}
