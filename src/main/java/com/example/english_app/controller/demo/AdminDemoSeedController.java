package com.example.english_app.controller.demo;

import com.example.english_app.dto.request.demo.DemoRoadmapCompletionRequest;
import com.example.english_app.dto.request.demo.DemoShowcaseRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.demo.DemoCourseFillStatusResponse;
import com.example.english_app.dto.response.demo.DemoRoadmapCompletionStatusResponse;
import com.example.english_app.dto.response.demo.DemoSeedStatusResponse;
import com.example.english_app.dto.response.demo.DemoShowcaseStatusResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.demo.DemoCourseFiller;
import com.example.english_app.service.demo.DemoRoadmapFinisher;
import com.example.english_app.service.demo.DemoShowcaseSeeder;
import com.example.english_app.service.demo.DemoStudentSeeder;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exists only when demo.seeder.enabled=true, so production never exposes it. */
@RestController
@RequestMapping("/api/v1/admin/demo-seed")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@ConditionalOnProperty(prefix = "demo.seeder", name = "enabled", havingValue = "true")
@Tag(name = "Admin Demo Seed", description = "Tạo lại tài khoản học viên demo có lịch sử học nhiều tháng")
public class AdminDemoSeedController {

    private final DemoStudentSeeder seeder;
    private final DemoShowcaseSeeder showcaseSeeder;
    private final DemoRoadmapFinisher roadmapFinisher;
    private final DemoCourseFiller courseFiller;

    @Operation(summary = "Xóa và tạo lại toàn bộ tài khoản demo", description = """
            Xóa mọi tài khoản thuộc tên miền demo rồi tạo lại học viên mẫu, học viên phụ và lịch sử giải đấu. \
            Chạy nền khoảng vài phút; xem tiến độ bằng GET cùng đường dẫn. Chỉ dùng trên cơ sở dữ liệu demo.""")
    @PostMapping
    public ResponseEntity<ApiResponse<DemoSeedStatusResponse>> reseed() {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(seeder.startReseed()));
    }

    @Operation(summary = "Trạng thái và kết quả lần tạo dữ liệu demo gần nhất")
    @GetMapping
    public ResponseEntity<ApiResponse<DemoSeedStatusResponse>> status() {
        return ResponseEntity.ok(ApiResponse.success(seeder.status()));
    }

    @Operation(summary = "Thêm một tài khoản demo đã dùng đủ mọi phần của ứng dụng", description = """
            Tạo (hoặc thay thế) đúng một học viên có chuỗi ngày học, ôn từ vựng, lịch sử luyện tập và gói trả phí \
            còn hạn. Mặc định: đã hoàn thành một lộ trình và đang học dở lộ trình mới. readyForFinalTest=true: học \
            xong lộ trình đầu, chưa làm bài đánh giá cuối lộ trình. level: cấp của lộ trình đầu (mặc định A2). \
            Không động tới tài khoản hay dữ liệu khác. Chạy nền; xem kết quả bằng GET /showcase.""")
    @PostMapping("/showcase")
    public ResponseEntity<ApiResponse<DemoShowcaseStatusResponse>> showcase(@Valid @RequestBody DemoShowcaseRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(
                showcaseSeeder.start(request.email(), request.fullName(), request.password(),
                        request.level() == null ? CefrLevel.A2 : request.level(),
                        Boolean.TRUE.equals(request.readyForFinalTest()))));
    }

    @Operation(summary = "Trạng thái và kết quả lần tạo tài khoản demo đầy đủ gần nhất")
    @GetMapping("/showcase")
    public ResponseEntity<ApiResponse<DemoShowcaseStatusResponse>> showcaseStatus() {
        return ResponseEntity.ok(ApiResponse.success(showcaseSeeder.status()));
    }

    @Operation(summary = "Hoàn thành lộ trình hiện tại của một học viên có sẵn", description = """
            Làm nốt mọi bài còn lại trong lộ trình hiện tại của học viên (theo email), rải từ ngày tạo lộ trình đến \
            hôm qua; không làm bài kiểm tra cuối khóa. Không xóa hay thay dữ liệu đã có. Chạy nền; xem kết quả bằng \
            GET /complete-roadmap.""")
    @PostMapping("/complete-roadmap")
    public ResponseEntity<ApiResponse<DemoRoadmapCompletionStatusResponse>> completeRoadmap(
            @Valid @RequestBody DemoRoadmapCompletionRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(
                roadmapFinisher.start(request.email())));
    }

    @Operation(summary = "Trạng thái và kết quả lần hoàn thành lộ trình gần nhất")
    @GetMapping("/complete-roadmap")
    public ResponseEntity<ApiResponse<DemoRoadmapCompletionStatusResponse>> completeRoadmapStatus() {
        return ResponseEntity.ok(ApiResponse.success(roadmapFinisher.status()));
    }

    @Operation(summary = "Nạp học viên mô phỏng vào các khóa học của giáo viên thật", description = """
            Với mọi khóa không do bộ tạo dữ liệu demo sinh ra (trừ khóa nháp): thêm các tuần còn thiếu kèm bài tập \
            trên nội dung đã xuất bản, ghi danh học viên mô phỏng có gói phù hợp, yêu cầu tham gia (đã duyệt, từ \
            chối, đang chờ), bài nộp đã chấm hoặc chờ nhận xét, nộp muộn, xin gia hạn, điểm danh buổi trực tuyến và \
            nhận xét định kỳ (khóa Pro Max). Không sửa tuần, bài tập hay học viên đã có; chạy lại chỉ bổ sung phần \
            còn thiếu. Chạy nền; xem kết quả bằng GET /courses.""")
    @PostMapping("/courses")
    public ResponseEntity<ApiResponse<DemoCourseFillStatusResponse>> fillCourses() {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(courseFiller.start()));
    }

    @Operation(summary = "Trạng thái và kết quả lần nạp dữ liệu khóa học gần nhất")
    @GetMapping("/courses")
    public ResponseEntity<ApiResponse<DemoCourseFillStatusResponse>> fillCoursesStatus() {
        return ResponseEntity.ok(ApiResponse.success(courseFiller.status()));
    }
}
