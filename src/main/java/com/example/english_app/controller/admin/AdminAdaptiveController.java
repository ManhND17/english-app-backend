package com.example.english_app.controller.admin;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ReviewCalibrationResponse;
import com.example.english_app.service.adaptive.evaluation.AdaptiveEvaluationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
@RequestMapping("/api/v1/admin/adaptive")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Adaptive", description = "Kiểm chứng mô hình cá nhân hóa v2 bằng dữ liệu học thật")
public class AdminAdaptiveController {

    private final AdaptiveEvaluationService evaluationService;

    @Operation(summary = "Đánh giá mô hình Elo và Kalman",
            description = "80% lịch sử cũ để cập nhật mô hình, 20% mới nhất để kiểm tra dự đoán. Trả log-loss, AUC, "
                    + "RMSE so với các mốc đơn giản và tham số tốt nhất tìm theo lưới.")
    @GetMapping("/model-evaluation")
    public ResponseEntity<ApiResponse<ModelEvaluationResponse>> modelEvaluation(
            @Parameter(description = "Từ ngày (mặc định: toàn bộ lịch sử)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Đến ngày, tính cả ngày này (mặc định: hôm nay)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(evaluationService.modelEvaluation(from, to)));
    }

    @Operation(summary = "Hiệu chỉnh mức chấm của phiên ôn từ vựng",
            description = "Tỉ lệ nhớ ở lần ôn kế tiếp theo mức Hard/Good/Easy, so với mục tiêu, kèm đề xuất chỉnh "
                    + "ngưỡng; và độ khớp giữa độ nhớ FSRS dự đoán với thực tế.")
    @GetMapping("/review-calibration")
    public ResponseEntity<ApiResponse<ReviewCalibrationResponse>> reviewCalibration(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(evaluationService.reviewCalibration(from, to)));
    }
}
