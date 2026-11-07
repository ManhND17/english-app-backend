package com.example.english_app.controller.ipa;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ipa.*;
import com.example.english_app.entity.enums.PhonemeType;
import com.example.english_app.entity.enums.PronunciationRuleCategory;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.audio.IpaTtsService;
import com.example.english_app.service.ipa.IpaPronunciationService;
import com.example.english_app.service.ipa.IpaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ipa/phonemes")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "IPA Phonemes", description = "Module 1: Học phát âm IPA & Quy tắc ngữ âm")
public class IpaController {

    private final IpaService ipaService;
    private final IpaPronunciationService ipaPronunciationService;
    private final IpaTtsService ipaTtsService;

    @Operation(summary = "Phát âm thanh động qua Azure TTS (Fallback tức thì nếu từ thiếu audio)")
    @GetMapping(value = "/tts/stream", produces = "audio/mpeg")
    public ResponseEntity<byte[]> streamTts(
            @RequestParam String text,
            @RequestParam(defaultValue = "WORD") String type,
            @RequestParam(defaultValue = "MALE") String voice,
            Authentication authentication) {

        Long userId = extractUserId(authentication);
        byte[] audioBytes = ipaTtsService.streamTts(userId, text, type, voice);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "audio/mpeg")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=86400")
                .body(audioBytes);
    }

    @Operation(summary = "Lấy danh sách tất cả các âm IPA")
    @GetMapping
    public ResponseEntity<ApiResponse<List<IpaPhonemeResponse>>> getAllPhonemes(
            @RequestParam(required = false) PhonemeType type,
            @RequestParam(required = false) Boolean isCommonError) {
        List<IpaPhonemeResponse> data = ipaService.getAllPhonemes(type, isCommonError);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(summary = "Lấy bảng nhiệt độ thành thạo 44 âm IPA của người dùng (Mastery Heatmap)")
    @GetMapping("/mastery")
    public ResponseEntity<ApiResponse<IpaMasterySummaryResponse>> getPhonemeMastery(Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(ipaService.getPhonemeMastery(userId)));
    }

    @Operation(summary = "Lấy danh sách các cặp âm dễ gây nhầm lẫn (Minimal Pairs)")
    @GetMapping("/minimal-pairs")
    public ResponseEntity<ApiResponse<List<IpaMinimalPairResponse>>> getMinimalPairs() {
        return ResponseEntity.ok(ApiResponse.success(ipaService.getMinimalPairs()));
    }

    @Operation(summary = "Lấy danh sách các Quy tắc Trọng âm & Ghép âm / Nối âm (Pronunciation Rules)")
    @GetMapping("/rules")
    public ResponseEntity<ApiResponse<List<PronunciationRuleResponse>>> getPronunciationRules(
            @RequestParam(required = false) PronunciationRuleCategory category) {
        return ResponseEntity.ok(ApiResponse.success(ipaService.getPronunciationRules(category)));
    }

    @Operation(summary = "Lấy chi tiết một Quy tắc Ngữ âm (kèm ví dụ, audio mẫu & giải thích)")
    @GetMapping("/rules/{id}")
    public ResponseEntity<ApiResponse<PronunciationRuleDetailResponse>> getPronunciationRuleDetail(
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(ipaService.getPronunciationRuleDetail(id)));
    }

    @Operation(summary = "Lấy chi tiết 1 âm IPA (kèm video khẩu hình, gợi ý sửa lỗi, từ ví dụ & trạng thái bookmark)")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<IpaPhonemeDetailResponse>> getPhonemeDetail(
            @PathVariable Short id,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        IpaPhonemeDetailResponse data = ipaService.getPhonemeDetail(userId, id);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(summary = "Lấy danh sách lịch sử luyện tập phát âm của 1 âm IPA (phân trang)")
    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<PageResponse<IpaPracticeHistoryResponse>>> getPracticeHistory(
            @PathVariable Short id,
            @RequestParam(required = false) Long exampleWordId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(
                ipaService.getPracticeHistory(userId, id, exampleWordId, page, size)));
    }

    @Operation(summary = "Lấy chi tiết kết quả chấm phát âm của 1 lần luyện tập IPA")
    @GetMapping("/history/{practiceId}")
    public ResponseEntity<ApiResponse<IpaPracticeHistoryDetailResponse>> getPracticeHistoryDetail(
            @PathVariable Long practiceId,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(
                ipaService.getPracticeHistoryDetail(userId, practiceId)));
    }

    @Operation(summary = "Lưu / Bỏ lưu âm IPA (Bookmark toggle) — trả về typed response")
    @PostMapping("/{id}/bookmark")
    public ResponseEntity<ApiResponse<IpaBookmarkResponse>> toggleBookmark(
            @PathVariable Short id,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        IpaBookmarkResponse data = ipaService.toggleBookmark(userId, id);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    @Operation(summary = "Lấy danh sách âm IPA đã lưu (Bookmark list) – sắp xếp mới nhất trước")
    @GetMapping("/bookmarks")
    public ResponseEntity<ApiResponse<List<IpaPhonemeBookmarkResponse>>> getBookmarkedPhonemes(
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(ipaService.getBookmarkedPhonemes(userId)));
    }

    @RateLimitedAi(description = "IPA pronunciation practice")
    @Operation(summary = "Luyện tập phát âm từ ví dụ (Gửi file audio chấm điểm AI)")
    @PostMapping(value = "/practice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PronunciationResultResponse>> practice(
            @RequestParam Long exampleWordId,
            @RequestParam MultipartFile audio,
            Authentication authentication) {
        Long userId = extractUserId(authentication);
        PronunciationResultResponse data = ipaPronunciationService.assess(userId, exampleWordId, audio);
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        Number userId = jwt.getClaim("userId");
        if (userId == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
        return userId.longValue();
    }
}
