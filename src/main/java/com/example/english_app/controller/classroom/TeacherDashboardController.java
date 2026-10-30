package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ActivityDay;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.AtRiskStudent;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.CommonMistakes;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.FinalResult;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.RecentActivity;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.ScoreDistribution;
import com.example.english_app.dto.response.classroom.TeacherDashboardResponses.SkillSummary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.classroom.TeacherDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The teacher overview's insight panels, over the courses the signed-in teacher runs. */
@RestController
@RequestMapping("/api/v1/teacher/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@Tag(name = "Teacher dashboard", description = "Số liệu trang tổng quan của giáo viên")
public class TeacherDashboardController {

    private final TeacherDashboardService dashboardService;

    @Operation(summary = "Bài nộp, bài được chấm, số học viên có học và số phút học theo ngày (tối đa 60 ngày)")
    @GetMapping("/submission-activity")
    public ResponseEntity<ApiResponse<List<ActivityDay>>> submissionActivity(
            Authentication authentication, @RequestParam(defaultValue = "14") int days) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.submissionActivity(userId(authentication), days)));
    }

    @Operation(summary = "Điểm trung bình theo loại bài, 30 ngày gần nhất so với 30 ngày trước đó")
    @GetMapping("/skill-summary")
    public ResponseEntity<ApiResponse<List<SkillSummary>>> skillSummary(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.skillSummary(userId(authentication))));
    }

    @Operation(summary = "Phân bố điểm bài đã chấm trong 30 ngày (5 khoảng), cả các lớp hoặc một lớp",
            description = "courseId tùy chọn; lớp không do giáo viên phụ trách trả các khoảng rỗng.")
    @GetMapping("/score-distribution")
    public ResponseEntity<ApiResponse<ScoreDistribution>> scoreDistribution(
            Authentication authentication, @RequestParam(required = false) Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.scoreDistribution(userId(authentication), courseId)));
    }

    @Operation(summary = "Học viên cần chú ý: hết gói, lâu không học, nộp trễ hoặc thiếu bài, điểm thấp")
    @GetMapping("/at-risk-students")
    public ResponseEntity<ApiResponse<List<AtRiskStudent>>> atRiskStudents(
            Authentication authentication, @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.atRiskStudents(userId(authentication), limit)));
    }

    @Operation(summary = "Hoạt động gần đây: nộp bài, chấm bài, vào lớp, tài liệu mới")
    @GetMapping("/recent-activity")
    public ResponseEntity<ApiResponse<List<RecentActivity>>> recentActivity(
            Authentication authentication, @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.recentActivity(userId(authentication), limit)));
    }

    @Operation(summary = "Kết quả kiểm tra cuối khóa gần đây của học viên trong lớp")
    @GetMapping("/final-assessments")
    public ResponseEntity<ApiResponse<List<FinalResult>>> finalAssessments(
            Authentication authentication, @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.recentFinalAssessments(userId(authentication), limit)));
    }

    @Operation(summary = "Từ vựng hay sai nhất và âm phát âm yếu nhất của học viên trong lớp")
    @GetMapping("/common-mistakes")
    public ResponseEntity<ApiResponse<CommonMistakes>> commonMistakes(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.commonMistakes(userId(authentication))));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
