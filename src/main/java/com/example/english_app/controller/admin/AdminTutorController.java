package com.example.english_app.controller.admin;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.tutor.TutorUsageResponse;
import com.example.english_app.service.tutor.TutorJobs;
import com.example.english_app.service.tutor.TutorUsageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/tutor")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin AI Tutor", description = "Thống kê và nạp lại kho kiến thức của gia sư AI")
public class AdminTutorController {

    private static final int DEFAULT_DAYS = 30;

    private final TutorUsageService usage;
    private final TutorJobs jobs;

    @Operation(summary = "Thống kê gia sư AI",
            description = "Số câu hỏi, lần tóm tắt, token theo ngày và theo vai trò; 10 người hỏi nhiều nhất; tỉ lệ "
                    + "câu trả lời lỗi; số tài liệu theo trạng thái. Mặc định 30 ngày gần nhất.")
    @GetMapping("/usage")
    public ResponseEntity<ApiResponse<TutorUsageResponse>> usage(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to == null ? AppTimeZone.now().toLocalDate() : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_DAYS - 1) : from;
        return ResponseEntity.ok(ApiResponse.success(usage.usage(start, end)));
    }

    @Operation(summary = "Nạp lại kho học liệu ngay",
            description = "Chạy nền: nhúng lại ngữ pháp, bài luyện, từ vựng đã đổi và quét tài liệu khóa học chưa đọc.")
    @PostMapping("/reindex")
    public ResponseEntity<ApiResponse<Void>> reindex() {
        jobs.reindexNow();
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success("Đã bắt đầu nạp lại kho kiến thức"));
    }
}
