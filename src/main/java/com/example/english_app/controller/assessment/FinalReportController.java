package com.example.english_app.controller.assessment;

import com.example.english_app.dto.request.NextRoadmapRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.RoadmapGenerationStatusResponse;
import com.example.english_app.dto.response.FinalAssessmentResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.assessment.FinalReportService;
import com.example.english_app.service.assessment.NextRoadmapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A student's end-of-roadmap reports. Taking the test itself is under the same path, in FinalTestController. */
@RestController
@RequestMapping("/api/v1/final-test/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Final test", description = "Kiểm tra cuối khóa và báo cáo")
public class FinalReportController {

    private final FinalReportService reportService;
    private final NextRoadmapService nextRoadmapService;

    @Operation(summary = "Báo cáo cuối khóa của tôi, mới nhất trước")
    @GetMapping
    public ResponseEntity<ApiResponse<List<FinalAssessmentResponse>>> myReports(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(reportService.myReports(userId(authentication))));
    }

    @Operation(summary = "Một báo cáo cuối khóa; status PENDING thì feedback còn null")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<FinalAssessmentResponse>> myReport(
            Authentication authentication, @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(reportService.myReport(userId(authentication), id)));
    }

    @Operation(summary = "Tạo lộ trình tiếp theo từ báo cáo",
            description = "Body tùy chọn: targetCefr, dailyStudyMinutes, focusSkills; thiếu thì theo gợi ý của báo cáo. "
                    + "Mỗi báo cáo tạo được một lộ trình (5103). Trả trạng thái tạo lộ trình như /onboarding/roadmap/status.")
    @PostMapping("/{id}/next-roadmap")
    public ResponseEntity<ApiResponse<RoadmapGenerationStatusResponse>> nextRoadmap(
            Authentication authentication, @PathVariable Long id,
            @Valid @RequestBody(required = false) NextRoadmapRequest request) {
        return ResponseEntity.ok(ApiResponse.success(nextRoadmapService.create(userId(authentication), id, request)));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
