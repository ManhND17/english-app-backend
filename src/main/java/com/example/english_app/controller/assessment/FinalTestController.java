package com.example.english_app.controller.assessment;

import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestCompleteResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.dto.response.assessment.FinalTestSkipResponse;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.assessment.FinalTestService;
import com.example.english_app.service.onboarding.PronunciationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/final-test")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Final Test", description = "Kiểm tra cuối khóa")
public class FinalTestController {

    private final FinalTestService finalTestService;
    private final PronunciationService pronunciationService;

    @Operation(summary = "Kiểm tra điều kiện làm bài kiểm tra cuối khóa")
    @GetMapping("/eligibility")
    public ResponseEntity<ApiResponse<FinalTestEligibilityResponse>> eligibility(Authentication auth) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(finalTestService.eligibility(userId(auth))));
    }

    @Operation(summary = "Bắt đầu hoặc tiếp tục bài kiểm tra cuối khóa")
    @PostMapping("/start")
    public ResponseEntity<ApiResponse<PlacementQuestionResponse>> start(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success(finalTestService.start(userId(auth))));
    }

    @Operation(summary = "Lấy câu hỏi hiện tại hoặc tiếp theo của phiên kiểm tra cuối khóa")
    @GetMapping("/next-question")
    public ResponseEntity<ApiResponse<PlacementQuestionResponse>> nextQuestion(
            Authentication auth,
            @RequestParam Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(finalTestService.nextQuestion(sessionId, userId(auth))));
    }

    @Operation(summary = "Nộp câu trả lời bài kiểm tra cuối khóa")
    @PostMapping("/submit-answer")
    public ResponseEntity<ApiResponse<PlacementQuestionResponse>> submitAnswer(
            Authentication auth,
            @Valid @RequestBody PlacementAnswerRequest request) {
        return ResponseEntity.ok(ApiResponse.success(finalTestService.submitAnswer(userId(auth), request)));
    }

    @Operation(summary = "Nộp câu trả lời phát âm bài kiểm tra cuối khóa")
    @PostMapping(value = "/pronunciation/submit-answer", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PlacementPronunciationAnswerResponse>> submitPronunciationAnswer(
            Authentication auth,
            @RequestParam("sessionId") Long sessionId,
            @RequestParam("questionId") Long questionId,
            @RequestParam("submissionId") UUID submissionId,
            @RequestPart("audioFile") MultipartFile audioFile) {
        if (audioFile == null || audioFile.isEmpty()) {
            throw ErrorCode.AUDIO_EMPTY_OR_CORRUPT.toException();
        }
        PlacementPronunciationAnswerResponse result = pronunciationService.submitPronunciationWithProgression(
                userId(auth), sessionId, questionId, submissionId, audioFile, TestPurpose.FINAL);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @Operation(summary = "Hoàn thành và chấm điểm bài kiểm tra cuối khóa")
    @PostMapping("/{sessionId}/complete")
    public ResponseEntity<ApiResponse<FinalTestCompleteResponse>> complete(
            Authentication auth,
            @PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(finalTestService.complete(sessionId, userId(auth))));
    }

    @Operation(summary = "Bỏ qua bài kiểm tra cuối khóa cho lộ trình hiện tại")
    @PostMapping("/skip")
    public ResponseEntity<ApiResponse<FinalTestSkipResponse>> skip(Authentication auth) {
        return ResponseEntity.ok(ApiResponse.success(finalTestService.skip(userId(auth))));
    }

    private Long userId(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        Number id = jwt.getClaim("userId");
        if (id == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return id.longValue();
    }
}

