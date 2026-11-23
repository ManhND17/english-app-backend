package com.example.english_app.controller.admin;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.admin.AdminDashboardOverviewResponse;
import com.example.english_app.dto.response.admin.AdminDashboardStatsResponse;
import com.example.english_app.entity.enums.StatsGranularity;
import com.example.english_app.service.admin.AdminDashboardService;
import com.example.english_app.service.admin.AdminDashboardStatsService;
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
}
