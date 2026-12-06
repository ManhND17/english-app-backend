package com.example.english_app.controller.admin;

import com.example.english_app.dto.request.adaptive.AhpRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.adaptive.evaluation.AhpResponse;
import com.example.english_app.dto.response.adaptive.evaluation.CatSimulationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ModelEvaluationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.RecommendationMetricsResponse;
import com.example.english_app.dto.response.adaptive.evaluation.ReviewCalibrationResponse;
import com.example.english_app.dto.response.adaptive.evaluation.RoadmapMetricsResponse;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.service.adaptive.evaluation.AdaptiveEvaluationService;
import com.example.english_app.service.adaptive.evaluation.RoadmapMetricsService;
import com.example.english_app.service.assessment.cat.CatSimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final CatSimulationService catSimulationService;
    private final RoadmapMetricsService roadmapMetricsService;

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

    @Operation(summary = "Chỉ số gợi ý học hôm nay",
            description = "Tỉ lệ bắt đầu, hoàn thành, phần thưởng và mức tăng mastery theo loại hoạt động; "
                    + "đường hoàn thành theo xác suất làm đúng dự đoán để kiểm tra quy tắc 85%.")
    @GetMapping("/recommendation-metrics")
    public ResponseEntity<ApiResponse<RecommendationMetricsResponse>> recommendationMetrics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(evaluationService.recommendationMetrics(from, to)));
    }

    @Operation(summary = "Chỉ số lộ trình theo ngày",
            description = "Theo từng ngày 1-7 của chặng: số ngày học đã bắt đầu, đã xong, xong ngay trong ngày đầu, "
                    + "đang kẹt (học dở ở ít nhất stall-days ngày) và số ngày lịch trung bình để xong; thời gian xong "
                    + "một chặng; kết quả bài kiểm tra cuối chặng. Lọc theo ngày bắt đầu (from, to).")
    @GetMapping("/roadmap-metrics")
    public ResponseEntity<ApiResponse<RoadmapMetricsResponse>> roadmapMetrics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(roadmapMetricsService.metrics(from, to)));
    }

    @Operation(summary = "Tính trọng số ưu tiên bằng AHP",
            description = "Nhận ma trận so sánh cặp 4 x 4 của từng giáo viên (NEED, GOAL, ROADMAP, DEADLINE, thang "
                    + "Saaty 1-9); trả trọng số, tỉ số nhất quán CR và giá trị cấu hình khi CR < 0,1. Không lưu gì.")
    @PostMapping("/ahp")
    public ResponseEntity<ApiResponse<AhpResponse>> ahp(@Valid @RequestBody AhpRequest request) {
        return ResponseEntity.ok(ApiResponse.success(evaluationService.ahp(request)));
    }

    @Operation(summary = "Mô phỏng bài kiểm tra thích ứng: staircase so với Bayes",
            description = "Học viên ảo có năng lực thật đã biết làm bài trên ngân hàng câu hỏi thật, cùng số câu. "
                    + "So sai số năng lực, tỉ lệ đúng bậc CEFR, độ phủ khoảng 90%, thời gian chọn câu; có kịch bản đoán "
                    + "đáp án và độ khó gắn sai. Kết quả mô phỏng không phải bằng chứng hiệu quả học thật.")
    @GetMapping("/cat-simulation")
    public ResponseEntity<ApiResponse<CatSimulationResponse>> catSimulation(
            @RequestParam(defaultValue = "PLACEMENT") TestPurpose purpose,
            @RequestParam(defaultValue = "500") int learners,
            @RequestParam(defaultValue = "42") long seed) {
        return ResponseEntity.ok(ApiResponse.success(catSimulationService.simulate(purpose, learners, seed)));
    }
}
