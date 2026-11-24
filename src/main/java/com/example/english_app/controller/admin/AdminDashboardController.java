package com.example.english_app.controller.admin;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse;
import com.example.english_app.dto.response.admin.AdminEngagementResponse;
import com.example.english_app.dto.response.admin.AdminLearningResponse;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse;
import com.example.english_app.entity.enums.StatsGranularity;
import com.example.english_app.service.admin.AdminDashboardService;
import com.example.english_app.service.admin.AdminDashboardStatsService;
import com.example.english_app.service.admin.AdminEngagementService;
import com.example.english_app.service.admin.AdminHealthService;
import com.example.english_app.service.admin.AdminLearningService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Dashboard", description = "System-wide figures for the admin overview")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;
    private final AdminDashboardStatsService statsService;
    private final AdminEngagementService engagementService;
    private final AdminLearningService learningService;
    private final AdminHealthService healthService;

    @Operation(summary = "Tổng quan hệ thống hiện tại: người dùng, khóa học, gói cước, học liệu và việc cần xử lý",
            description = "Mọi con số được đếm trên toàn bộ dữ liệu; alerts xếp theo mức độ nghiêm trọng")
    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<AdminDashboardOverviewResponse>> overview() {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.overview()));
    }

    @Operation(summary = "Số liệu theo khoảng thời gian, so với kỳ liền trước cùng độ dài",
            description = "from/to mặc định 30 ngày gần nhất (tối đa 366 ngày); granularity DAY, WEEK hoặc MONTH, "
                    + "bỏ trống thì tự chọn theo độ dài khoảng. Doanh thu chỉ tính đơn Google Play thật")
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<AdminDashboardStatsResponse>> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) StatsGranularity granularity) {
        return ResponseEntity.ok(ApiResponse.success(statsService.stats(from, to, granularity)));
    }

    @Operation(summary = "Mức độ học và giữ chân học viên: DAU/WAU/MAU, thời gian học, phễu kích hoạt, cohort theo tuần",
            description = "from/to mặc định 30 ngày gần nhất (tối đa 366 ngày). DAU/WAU/MAU và cohort tính đến ngày to; "
                    + "phễu gồm học viên đăng ký trong khoảng; chuỗi ngày học là hiện tại")
    @GetMapping("/engagement")
    public ResponseEntity<ApiResponse<AdminEngagementResponse>> engagement(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(engagementService.engagement(from, to)));
    }

    @Operation(summary = "Kết quả học tập và chất lượng học liệu: kỹ năng, trình độ CEFR, lộ trình, luyện nói, bài luyện",
            description = "from/to mặc định 30 ngày gần nhất (tối đa 366 ngày). Mức thành thạo, trình độ và % hoàn thành "
                    + "lộ trình là hiện tại; hoạt động, phiên nói và lượt làm bài tính trong khoảng")
    @GetMapping("/learning")
    public ResponseEntity<ApiResponse<AdminLearningResponse>> learning(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(learningService.learning(from, to)));
    }

    @Operation(summary = "Tình trạng hàng đợi nền và gửi thông báo đẩy hiện tại",
            description = "Mỗi hàng đợi: đang chờ, đang chạy, lỗi hẳn, bị kẹt (chờ hoặc chạy quá ngưỡng phút) và tuổi "
                    + "của việc chờ lâu nhất; push: tỉ lệ gửi thành công của các thông báo tạo trong vài ngày gần đây")
    @GetMapping("/system-health")
    public ResponseEntity<ApiResponse<AdminSystemHealthResponse>> systemHealth() {
        return ResponseEntity.ok(ApiResponse.success(healthService.health()));
    }
}
