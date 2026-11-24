package com.example.english_app.controller.leaderboard;

import com.example.english_app.dto.request.leaderboard.LeaderboardSettingsRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.leaderboard.GlobalLeaderboardResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardSettingsResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardSummaryResponse;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.leaderboard.GlobalLeaderboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
@Tag(name = "Leaderboard", description = "Bảng xếp hạng toàn hệ thống theo XP và thời gian học")
public class LeaderboardController {

    private final GlobalLeaderboardService leaderboardService;
    private final UserRepository userRepository;

    @Operation(summary = "Bảng xếp hạng toàn hệ thống",
            description = "Trả về top N, vị trí của học viên đang xem và những người xung quanh. Giáo viên và admin xem chế độ chỉ đọc, không có phần me.")
    @GetMapping("/api/v1/leaderboards/global")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<GlobalLeaderboardResponse>> getGlobal(
            @RequestParam(defaultValue = "XP") LeaderboardMetric metric,
            @RequestParam(defaultValue = "WEEKLY") LeaderboardPeriod period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "3") int around) {
        return ResponseEntity.ok(ApiResponse.success(
                leaderboardService.getLeaderboard(currentUserId(), metric, period, from, to, limit, around)));
    }

    @Operation(summary = "Tóm tắt hạng của tôi trong tuần (XP và thời gian học)")
    @GetMapping("/api/v1/leaderboards/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<LeaderboardSummaryResponse>> getMySummary() {
        return ResponseEntity.ok(ApiResponse.success(leaderboardService.getSummary(currentUserId())));
    }

    @Operation(summary = "Bật/tắt hiển thị trên bảng xếp hạng và thông báo xếp hạng hằng ngày")
    @PatchMapping("/api/v1/users/me/leaderboard-settings")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<LeaderboardSettingsResponse>> updateSettings(
            @Valid @RequestBody LeaderboardSettingsRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                leaderboardService.updateSettings(currentUserId(), request.getVisible(), request.getNotificationsEnabled())));
    }

    private Long currentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).map(User::getId).orElse(null);
    }
}
