package com.example.english_app.controller.league;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.dto.response.league.LeagueCohortDetail;
import com.example.english_app.dto.response.league.LeagueCohortPage;
import com.example.english_app.dto.response.league.LeagueOverviewResponse;
import com.example.english_app.dto.response.league.LeagueStudentDetail;
import com.example.english_app.dto.response.league.LeagueStudentHit;
import com.example.english_app.dto.response.league.LeagueWeekResponse;
import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.AdminLeagueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/leagues")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin League", description = "Quản trị giải đấu hằng tuần")
public class AdminLeagueController {

    private final AdminLeagueService adminLeagueService;
    private final UserRepository userRepository;

    @Operation(summary = "Các tuần đã có giải đấu, mới nhất trước (luôn gồm tuần hiện tại)")
    @GetMapping("/weeks")
    public ResponseEntity<ApiResponse<List<LeagueWeekResponse>>> weeks(@RequestParam(defaultValue = "20") int limit) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.weeks(limit)));
    }

    @Operation(summary = "Tổng quan một tuần: số nhóm, số người và kết quả lên/xuống hạng theo từng hạng",
            description = "Bỏ trống weekStart là tuần hiện tại. weekStart phải là thứ Hai, không ở tương lai.")
    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<LeagueOverviewResponse>> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.overview(weekStart)));
    }

    @Operation(summary = "Danh sách nhóm của một hạng trong một tuần (phân trang)")
    @GetMapping("/cohorts")
    public ResponseEntity<ApiResponse<LeagueCohortPage>> cohorts(
            @RequestParam LeagueTier tier,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.cohorts(weekStart, tier, page, size)));
    }

    @Operation(summary = "Chi tiết một nhóm: từng thành viên với tên, email, XP, thứ hạng và vùng lên/xuống hạng")
    @GetMapping("/cohorts/{cohortId}")
    public ResponseEntity<ApiResponse<LeagueCohortDetail>> cohort(@PathVariable long cohortId) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.cohort(cohortId)));
    }

    @Operation(summary = "Tìm học viên theo tên hoặc email, kèm hạng và nhóm tuần này")
    @GetMapping("/students")
    public ResponseEntity<ApiResponse<List<LeagueStudentHit>>> searchStudents(@RequestParam String q) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.searchStudents(q)));
    }

    @Operation(summary = "Giải đấu của một học viên: hạng hiện tại, nhóm tuần này và lịch sử các tuần đã chốt")
    @GetMapping("/students/{userId}")
    public ResponseEntity<ApiResponse<LeagueStudentDetail>> student(@PathVariable long userId) {
        return ResponseEntity.ok(ApiResponse.success(adminLeagueService.student(userId)));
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
