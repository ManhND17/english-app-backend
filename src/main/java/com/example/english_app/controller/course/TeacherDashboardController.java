package com.example.english_app.controller.course;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.ActivityDay;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.Agenda;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.AtRiskStudent;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.CommonMistakes;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.CourseHealth;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.FinalResult;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.Overview;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.RecentActivity;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.ScoreDistribution;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.SkillSummary;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.course.TeacherAgendaService;
import com.example.english_app.service.course.TeacherCourseHealthService;
import com.example.english_app.service.course.TeacherDashboardService;
import com.example.english_app.service.course.TeacherDashboardService.Scope;
import com.example.english_app.service.course.TeacherOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * The teacher overview's insight panels, over the courses the signed-in teacher runs or, with {@code courseId}, over
 * one of them (a course they do not run gives empty panels).
 */
@RestController
@RequestMapping("/api/v1/teacher/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@Tag(name = "Teacher dashboard", description = "Số liệu trang tổng quan của giáo viên")
public class TeacherDashboardController {

    private final TeacherDashboardService dashboardService;
    private final TeacherOverviewService overviewService;
    private final TeacherAgendaService agendaService;
    private final TeacherCourseHealthService courseHealthService;

    @Operation(summary = "Toàn bộ số liệu khi mở trang tổng quan: khóa học (kèm bài tập và thống kê nộp), nộp bài theo "
            + "ngày, năng lực theo kỹ năng, học viên cần chú ý, hoạt động gần đây",
            description = "Phần nào lỗi trả danh sách rỗng và có tên trong failedSections; các phần khác vẫn trả về. "
                    + "Phân bố điểm có bộ lọc riêng nên vẫn gọi /score-distribution.")
    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<Overview>> overview(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "14") int days,
            @RequestParam(defaultValue = "5") int atRiskLimit,
            @RequestParam(defaultValue = "8") int feedLimit) {
        return ResponseEntity.ok(ApiResponse.success(
                overviewService.overview(userId(authentication), courseId, days, atRiskLimit, feedLimit)));
    }

    @Operation(summary = "Việc cần làm: bài chờ chấm (số nộp trễ), yêu cầu gia hạn chờ duyệt, nhận xét định kỳ quá hạn "
            + "và sắp đến hạn (7 ngày), buổi live hôm nay, hạn nộp và buổi live 7 ngày tới")
    @GetMapping("/agenda")
    public ResponseEntity<ApiResponse<Agenda>> agenda(
            Authentication authentication, @RequestParam(required = false) Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(agendaService.agenda(scope(authentication, courseId))));
    }

    @Operation(summary = "Lịch 7 ngày của giáo viên: buổi live của các tuần đã công bố (kể cả buổi đã hủy) và hạn nộp bài",
            description = "from (yyyy-MM-dd) mặc định thứ Hai tuần này; trả 7 ngày tính từ from.")
    @GetMapping("/schedule")
    public ResponseEntity<ApiResponse<WeekSchedule>> schedule(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return ResponseEntity.ok(ApiResponse.success(agendaService.schedule(scope(authentication, courseId), from)));
    }

    @Operation(summary = "Tình hình từng khóa học: học viên học trong 7 ngày, tỉ lệ nộp đúng hạn, hoàn thành kế hoạch tuần, "
            + "dự live, điểm trung bình so với 30 ngày trước, số học viên cần chú ý")
    @GetMapping("/course-health")
    public ResponseEntity<ApiResponse<List<CourseHealth>>> courseHealth(
            Authentication authentication, @RequestParam(required = false) Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(courseHealthService.courseHealth(scope(authentication, courseId))));
    }

    @Operation(summary = "Bài nộp, bài được chấm, số học viên có học và số phút học theo ngày (tối đa 60 ngày)")
    @GetMapping("/submission-activity")
    public ResponseEntity<ApiResponse<List<ActivityDay>>> submissionActivity(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "14") int days) {
        return ResponseEntity.ok(ApiResponse.success(
                dashboardService.submissionActivity(scope(authentication, courseId), days)));
    }

    @Operation(summary = "Điểm trung bình theo loại bài, 30 ngày gần nhất so với 30 ngày trước đó")
    @GetMapping("/skill-summary")
    public ResponseEntity<ApiResponse<List<SkillSummary>>> skillSummary(
            Authentication authentication, @RequestParam(required = false) Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.skillSummary(scope(authentication, courseId))));
    }

    @Operation(summary = "Phân bố điểm bài đã chấm (5 khoảng) trong một khoảng ngày, cả các khóa học hoặc một khóa học",
            description = "courseId, from, to (yyyy-MM-dd) đều tùy chọn; mặc định 30 ngày gần nhất, tối đa 1 năm. "
                    + "Khóa học không do giáo viên phụ trách trả các khoảng rỗng.")
    @GetMapping("/score-distribution")
    public ResponseEntity<ApiResponse<ScoreDistribution>> scoreDistribution(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(
                dashboardService.scoreDistribution(userId(authentication), courseId, from, to)));
    }

    @Operation(summary = "Học viên cần chú ý: hết gói, lâu không học, nộp trễ hoặc thiếu bài, điểm thấp",
            description = "Mỗi học viên một dòng; reasons liệt kê mọi lý do ở mọi khóa học (nặng nhất trước), "
                    + "lastActiveOn là ngày học gần nhất.")
    @GetMapping("/at-risk-students")
    public ResponseEntity<ApiResponse<List<AtRiskStudent>>> atRiskStudents(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                dashboardService.atRiskStudents(scope(authentication, courseId), limit)));
    }

    @Operation(summary = "Hoạt động gần đây: nộp bài, chấm bài, vào khóa học, tài liệu mới")
    @GetMapping("/recent-activity")
    public ResponseEntity<ApiResponse<List<RecentActivity>>> recentActivity(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "8") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                dashboardService.recentActivity(scope(authentication, courseId), limit)));
    }

    @Operation(summary = "Kết quả kiểm tra cuối khóa gần đây của học viên trong khóa học")
    @GetMapping("/final-assessments")
    public ResponseEntity<ApiResponse<List<FinalResult>>> finalAssessments(
            Authentication authentication,
            @RequestParam(required = false) Long courseId,
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                dashboardService.recentFinalAssessments(scope(authentication, courseId), limit)));
    }

    @Operation(summary = "Từ vựng hay sai nhất và âm phát âm yếu nhất của học viên trong khóa học")
    @GetMapping("/common-mistakes")
    public ResponseEntity<ApiResponse<CommonMistakes>> commonMistakes(
            Authentication authentication, @RequestParam(required = false) Long courseId) {
        return ResponseEntity.ok(ApiResponse.success(dashboardService.commonMistakes(scope(authentication, courseId))));
    }

    private Scope scope(Authentication authentication, Long courseId) {
        return dashboardService.scope(userId(authentication), courseId);
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
