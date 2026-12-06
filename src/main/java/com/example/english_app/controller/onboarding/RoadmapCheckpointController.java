package com.example.english_app.controller.onboarding;

import com.example.english_app.dto.request.roadmap.RoadmapCheckpointSubmitRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.roadmap.RoadmapCheckpointResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.roadmap.RoadmapCheckpointService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/onboarding/roadmap")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Roadmap checkpoint", description = "Bài kiểm tra cuối chặng của lộ trình")
public class RoadmapCheckpointController {

    private final RoadmapCheckpointService checkpointService;

    @Operation(summary = "Bắt đầu hoặc tiếp tục bài kiểm tra cuối chặng",
            description = "Chỉ khi mọi bài của chặng đã xong và chặng có bài kiểm tra (milestones[].checkpoint.state = "
                    + "AVAILABLE). Đang có lượt chưa nộp thì trả lại lượt đó. Chưa trả đáp án đúng.")
    @PostMapping("/stages/{weekNumber}/checkpoint")
    public ResponseEntity<ApiResponse<RoadmapCheckpointResponse>> start(
            @PathVariable @Min(1) int weekNumber, Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(checkpointService.start(userId(authentication), weekNumber)));
    }

    @Operation(summary = "Nộp bài kiểm tra cuối chặng",
            description = "answers: chỉ số lựa chọn (0-3) theo thứ tự câu hỏi, null là bỏ qua. Đạt passPercent thì mở "
                    + "chặng tiếp theo. Trả điểm, đáp án đúng và lựa chọn của từng câu.")
    @PostMapping("/checkpoints/{checkpointId}/submit")
    public ResponseEntity<ApiResponse<RoadmapCheckpointResponse>> submit(
            @PathVariable Long checkpointId,
            @Valid @RequestBody RoadmapCheckpointSubmitRequest request,
            Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(checkpointService.submit(userId(authentication), checkpointId,
                        request.getAnswers())));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw new AppException(ErrorCode.UNAUTHORIZED);
        return id.longValue();
    }
}
