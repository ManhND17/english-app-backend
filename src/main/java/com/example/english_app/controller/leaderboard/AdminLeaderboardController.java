package com.example.english_app.controller.leaderboard;

import com.example.english_app.dto.request.leaderboard.LeaderboardExclusionRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.leaderboard.AdminLeaderboardPageResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardExclusionResponse;
import com.example.english_app.dto.response.leaderboard.LeaderboardJobRunResponse;
import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.entity.enums.LeaderboardPeriod;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.leaderboard.AdminLeaderboardService;
import com.example.english_app.service.leaderboard.GlobalLeaderboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/leaderboards")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Leaderboard", description = "Quản trị bảng xếp hạng toàn hệ thống và job thông báo")
public class AdminLeaderboardController {

    private final AdminLeaderboardService service;
    private final GlobalLeaderboardService globalLeaderboardService;
    private final UserRepository userRepository;

    @Operation(summary = "Bảng xếp hạng toàn hệ thống có phân trang và tìm kiếm theo tên hoặc email")
    @GetMapping("/global")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<ApiResponse<AdminLeaderboardPageResponse>> global(
            @RequestParam(defaultValue = "XP") LeaderboardMetric metric,
            @RequestParam(defaultValue = "WEEKLY") LeaderboardPeriod period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(service.page(metric, period, from, to, q, page, size,
                globalLeaderboardService.teacherStudentIds(currentUserId()))));
    }

    @Operation(summary = "Xuất bảng xếp hạng toàn hệ thống ra CSV")
    @GetMapping("/global/export")
    @PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "XP") LeaderboardMetric metric,
            @RequestParam(defaultValue = "WEEKLY") LeaderboardPeriod period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        String suffix = (from != null && to != null) ? (from + "-to-" + to) : period.name().toLowerCase();
        String filename = "leaderboard-" + metric.name().toLowerCase() + "-" + suffix + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(service.exportCsv(metric, period, from, to).getBytes(StandardCharsets.UTF_8));
    }

    @Operation(summary = "Danh sách tài khoản bị loại khỏi bảng xếp hạng")
    @GetMapping("/exclusions")
    public ResponseEntity<ApiResponse<List<LeaderboardExclusionResponse>>> exclusions() {
        return ResponseEntity.ok(ApiResponse.success(service.exclusions()));
    }

    @Operation(summary = "Loại một học viên khỏi bảng xếp hạng (cập nhật lý do nếu đã bị loại)")
    @PostMapping("/exclusions")
    public ResponseEntity<ApiResponse<Void>> exclude(@Valid @RequestBody LeaderboardExclusionRequest request) {
        service.exclude(currentUserId(), request.getUserId(), request.getReason());
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(summary = "Đưa học viên trở lại bảng xếp hạng")
    @DeleteMapping("/exclusions/{userId}")
    public ResponseEntity<ApiResponse<Void>> include(@PathVariable Long userId) {
        service.include(currentUserId(), userId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @Operation(summary = "Lịch sử chạy job thông báo xếp hạng")
    @GetMapping("/job-runs")
    public ResponseEntity<ApiResponse<List<LeaderboardJobRunResponse>>> jobRuns(
            @RequestParam(defaultValue = "30") int limit) {
        return ResponseEntity.ok(ApiResponse.success(service.jobRuns(limit)));
    }

    @Operation(summary = "Chạy lại job thông báo của hôm nay (nền); dryRun=true chỉ tính, không gửi")
    @PostMapping("/job-runs/rerun")
    public ResponseEntity<ApiResponse<Void>> rerun(@RequestParam(defaultValue = "false") boolean dryRun) {
        service.rerunToday(dryRun, currentUserId());
        return ResponseEntity.accepted().body(ApiResponse.success(null, "Đã yêu cầu chạy lại"));
    }

    private Long currentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).map(User::getId).orElse(null);
    }
}
