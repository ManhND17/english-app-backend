package com.example.english_app.controller.adaptive;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.roadmap.RoadmapVersionDetailResponse;
import com.example.english_app.dto.response.roadmap.RoadmapVersionSummaryResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.roadmap.RoadmapHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/onboarding/roadmap/history")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Onboarding", description = "Roadmap history across placement retakes")
public class RoadmapHistoryController {

    private final RoadmapHistoryService historyService;

    @GetMapping
    @Operation(summary = "List every roadmap generated for the student, newest first")
    public ResponseEntity<ApiResponse<List<RoadmapVersionSummaryResponse>>> history(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(historyService.history(userId(authentication))));
    }

    @GetMapping("/{version}")
    @Operation(summary = "Get one roadmap version with its stored progress")
    public ResponseEntity<ApiResponse<RoadmapVersionDetailResponse>> version(
            Authentication authentication, @PathVariable int version) {
        return ResponseEntity.ok(ApiResponse.success(historyService.version(userId(authentication), version)));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
