package com.example.english_app.controller.demo;

import com.example.english_app.dto.request.demo.DemoShowcaseRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.demo.DemoSeedStatusResponse;
import com.example.english_app.dto.response.demo.DemoShowcaseStatusResponse;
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
            Tạo (hoặc thay thế) đúng một học viên: đã hoàn thành một lộ trình, đang học dở lộ trình mới, có chuỗi ngày học,             lịch sử luyện tập và gói trả phí còn hạn. Không động tới tài khoản hay dữ liệu khác. Chạy nền; xem kết quả             bằng GET /showcase.""")
    @PostMapping("/showcase")
    public ResponseEntity<ApiResponse<DemoShowcaseStatusResponse>> showcase(@Valid @RequestBody DemoShowcaseRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.success(
                showcaseSeeder.start(request.email(), request.fullName(), request.password())));
    }

    @Operation(summary = "Trạng thái và kết quả lần tạo tài khoản demo đầy đủ gần nhất")
    @GetMapping("/showcase")
    public ResponseEntity<ApiResponse<DemoShowcaseStatusResponse>> showcaseStatus() {
        return ResponseEntity.ok(ApiResponse.success(showcaseSeeder.status()));
    }
}
