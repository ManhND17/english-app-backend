package com.example.english_app.controller.gamification;

import com.example.english_app.dto.request.vocabularyreview.VocabularyReviewAnswerRequest;
import com.example.english_app.dto.request.vocabularyreview.VocabularyReviewStartRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewAnswerResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewHintResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSessionResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyReviewSummaryResponse;
import com.example.english_app.dto.response.vocabularyreview.VocabularyWordHistoryResponse;
import com.example.english_app.service.vocabulary.review.VocabularyReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/gamification/vocabulary-reviews")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Vocabulary Review", description = "Ôn từ vựng có kiểm tra: server ra bài, giữ đáp án và chấm")
public class VocabularyReviewController {

    private final VocabularyReviewService reviewService;

    @Operation(summary = "Tạo phiên ôn (hoặc trả phiên đang làm dở)",
            description = "Lấy các từ đến hạn có độ nhớ thấp nhất, mỗi từ 1–3 bài theo độ nhớ, xếp xen kẽ. "
                    + "Không trả đáp án.")
    @PostMapping("/sessions")
    public ResponseEntity<ApiResponse<VocabularyReviewSessionResponse>> start(
            @Valid @RequestBody(required = false) VocabularyReviewStartRequest request) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.start(request)));
    }

    @Operation(summary = "Xem phiên ôn (tiếp tục làm)")
    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<VocabularyReviewSessionResponse>> get(@PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.get(sessionId)));
    }

    @Operation(summary = "Xin gợi ý cho bài hiện tại", description = "Trả lời đúng sau khi xin gợi ý tính là Hard.")
    @PostMapping("/sessions/{sessionId}/exercises/{position}/hint")
    public ResponseEntity<ApiResponse<VocabularyReviewHintResponse>> hint(@PathVariable Long sessionId,
                                                                         @PathVariable int position) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.hint(sessionId, position)));
    }

    @Operation(summary = "Nộp bài hiện tại",
            description = "Bài chọn gửi key, bài gõ gửi từ, bài nối gửi pairs. Gửi lại bài đã chấm trả kết quả cũ.")
    @PostMapping("/sessions/{sessionId}/exercises/{position}")
    public ResponseEntity<ApiResponse<VocabularyReviewAnswerResponse>> answer(@PathVariable Long sessionId,
            @PathVariable int position, @Valid @RequestBody VocabularyReviewAnswerRequest request) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.answer(sessionId, position, request)));
    }

    @Operation(summary = "Kết thúc phiên ôn và xem tổng kết")
    @PostMapping("/sessions/{sessionId}/complete")
    public ResponseEntity<ApiResponse<VocabularyReviewSummaryResponse>> complete(@PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.complete(sessionId)));
    }

    @Operation(summary = "\"Tôi biết từ này rồi\"",
            description = "Trả một phiên một bài gõ từ theo nghĩa, không gợi ý. Đúng: từ bắt đầu như Easy; sai: Again.")
    @PostMapping("/known/{vocabularyId}")
    public ResponseEntity<ApiResponse<VocabularyReviewSessionResponse>> knownCheck(@PathVariable Long vocabularyId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.knownCheck(vocabularyId)));
    }

    @Operation(summary = "Sở cứ của một từ: trạng thái trí nhớ và các bài đã làm gần nhất")
    @GetMapping("/words/{vocabularyId}/history")
    public ResponseEntity<ApiResponse<VocabularyWordHistoryResponse>> history(@PathVariable Long vocabularyId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.history(vocabularyId)));
    }
}
