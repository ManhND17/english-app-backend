package com.example.english_app.controller.admin;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.admin.AdminTeachingScheduleResponse;
import com.example.english_app.dto.response.course.TeacherDashboardResponses.WeekSchedule;
import com.example.english_app.service.admin.AdminTeachingScheduleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/teaching-schedule")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Teaching Schedule", description = "Lịch giảng dạy của giáo viên để admin xếp lịch")
public class AdminTeachingScheduleController {

    private final AdminTeachingScheduleService scheduleService;

    @Operation(summary = "Tải giảng dạy 7 ngày của mọi giáo viên đang hoạt động",
            description = "from (yyyy-MM-dd) mặc định thứ Hai tuần này. Mỗi giáo viên: số khóa đang chạy, số buổi trực tuyến, "
                    + "tổng phút, số cặp buổi trùng giờ và tải theo từng ngày; không tính buổi đã hủy.")
    @GetMapping
    public ResponseEntity<ApiResponse<AdminTeachingScheduleResponse>> week(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return ResponseEntity.ok(ApiResponse.success(scheduleService.week(from)));
    }

    @Operation(summary = "Lịch 7 ngày của một giáo viên: buổi trực tuyến (gồm cả buổi đã hủy) và hạn nộp bài",
            description = "from (yyyy-MM-dd) mặc định thứ Hai tuần này. Người dùng không phải giáo viên trả USER_NOT_FOUND.")
    @GetMapping("/teachers/{teacherId}")
    public ResponseEntity<ApiResponse<WeekSchedule>> teacherWeek(
            @PathVariable Long teacherId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return ResponseEntity.ok(ApiResponse.success(scheduleService.teacherWeek(teacherId, from)));
    }
}
