package com.example.english_app.controller.league;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.AdminLeagueService;
import com.example.english_app.service.league.LeagueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/leagues")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin League", description = "Quản trị giải đấu hằng tuần")
public class AdminLeagueController {

    private final LeagueService leagueService;
    private final AdminLeagueService adminLeagueService;
    private final UserRepository userRepository;

    @Operation(summary = "Tổng quan giải đấu tuần này: số nhóm và số người theo từng hạng")
    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<LeagueOverviewResponse>> overview() {
        return ResponseEntity.ok(ApiResponse.success(leagueService.overview()));
    }

    @Operation(summary = "Lịch sử chạy job giải đấu")
    @GetMapping("/job-runs")
    public ResponseEntity<ApiResponse<List<LeaderboardJobRunResponse>>> runs(@RequestParam(defaultValue = "30") int limit) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.runs(limit)));
    }

    @Operation(summary = "Chạy lại job giải đấu của hôm nay (nền, an toàn khi lặp lại)")
    @PostMapping("/job-runs/rerun")
    public ResponseEntity<ApiResponse<Void>> rerun() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        adminLeagueService.rerun(userRepository.findByEmail(email).map(User::getId).orElse(null));
        return ResponseEntity.accepted().body(ApiResponse.success(null, "Đã yêu cầu chạy lại"));
    }
}
