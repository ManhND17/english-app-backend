package com.example.english_app.controller.adaptive;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.adaptive.LearnerProfileResponse;
import com.example.english_app.dto.response.adaptive.MilestonesResponse;
import com.example.english_app.dto.response.adaptive.ProgressHistoryResponse;
import com.example.english_app.dto.response.adaptive.ProgressSummaryResponse;
import com.example.english_app.dto.response.adaptive.StudyTimeResponse;
import com.example.english_app.dto.response.adaptive.TodayPlanResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.activity.StudyTimeService;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.milestone.MilestoneProgressService;
import com.example.english_app.service.adaptive.progress.ProgressHistoryService;
import com.example.english_app.service.adaptive.progress.ProgressSummaryService;
import com.example.english_app.service.adaptive.recommendation.TodayPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Adaptive Learning", description = "Learner profile and adaptive daily plan")
public class AdaptiveLearningController {

    private final TodayPlanService todayPlanService;
    private final LearnerProfileService learnerProfileService;
    private final StudyTimeService studyTimeService;
    private final ProgressSummaryService progressSummaryService;
    private final ProgressHistoryService progressHistoryService;
    private final MilestoneProgressService milestoneProgressService;

    @GetMapping("/recommendations/today")
    @Operation(summary = "Get today's persisted adaptive learning plan")
    public ResponseEntity<ApiResponse<TodayPlanResponse>> today(
            Authentication authentication,
            @RequestParam(required = false) Integer budgetMinutes) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(todayPlanService.getTodayPlan(
                        userId(authentication), budgetMinutes)));
    }

    @GetMapping("/learner/profile")
    @Operation(summary = "Get the current learner profile")
    public ResponseEntity<ApiResponse<LearnerProfileResponse>> profile(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(learnerProfileService.getProfile(userId(authentication))));
    }

    @GetMapping("/learner/study-time")
    @Operation(summary = "Get study minutes of today and the last N days (1-30, default 7)")
    public ResponseEntity<ApiResponse<StudyTimeResponse>> studyTime(
            Authentication authentication,
            @RequestParam(required = false) Integer days) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(studyTimeService.getStudyTime(userId(authentication), days)));
    }

    @GetMapping("/learner/progress/summary")
    @Operation(summary = "Progress summary: today, streak, focus skills and changes over the last 7 days")
    public ResponseEntity<ApiResponse<ProgressSummaryResponse>> progressSummary(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(progressSummaryService.summary(userId(authentication))));
    }

    @GetMapping("/learner/progress/history")
    @Operation(summary = "Day-by-day progress for charts; range 7d, 30d (default) or 90d")
    public ResponseEntity<ApiResponse<ProgressHistoryResponse>> progressHistory(
            Authentication authentication,
            @RequestParam(required = false) String range) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(progressHistoryService.history(userId(authentication), range)));
    }

    @GetMapping("/learner/milestones")
    @Operation(summary = "Get achieved milestones and progress towards the next milestones")
    public ResponseEntity<ApiResponse<MilestonesResponse>> milestones(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(milestoneProgressService.milestones(userId(authentication))));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
