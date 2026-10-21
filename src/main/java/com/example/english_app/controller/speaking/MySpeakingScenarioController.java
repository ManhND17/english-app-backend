package com.example.english_app.controller.speaking;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.dto.request.CustomScenarioRequest;
import com.example.english_app.dto.request.ScenarioSuggestRequest;
import com.example.english_app.dto.response.AiUsageResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.CustomScenarioResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.ScenarioSuggestResponse;
import com.example.english_app.service.speaking.CustomScenarioService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "My Speaking Scenarios", description = "Kịch bản luyện nói do người học tự tạo (chỉ người tạo dùng được)")
public class MySpeakingScenarioController {

    private final CustomScenarioService service;

    @Operation(summary = "Danh sách kịch bản của tôi (mới nhất trước)")
    @GetMapping("/speaking-scenarios")
    public ResponseEntity<ApiResponse<PageResponse<CustomScenarioResponse>>> list(
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(service.list(pageable)));
    }

    @Operation(summary = "Chi tiết một kịch bản của tôi")
    @GetMapping("/speaking-scenarios/{id}")
    public ResponseEntity<ApiResponse<CustomScenarioResponse>> get(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(service.get(id)));
    }

    @Operation(summary = "Tạo kịch bản", description = "Không gọi AI. Vượt số kịch bản của gói trả CUSTOM_SCENARIO_LIMIT_REACHED.")
    @PostMapping("/speaking-scenarios")
    public ResponseEntity<ApiResponse<CustomScenarioResponse>> create(@Valid @RequestBody CustomScenarioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(service.create(request), "Tạo kịch bản thành công"));
    }

    @Operation(summary = "Sửa kịch bản", description = "Các phiên đã bắt đầu không bị ảnh hưởng.")
    @PutMapping("/speaking-scenarios/{id}")
    public ResponseEntity<ApiResponse<CustomScenarioResponse>> update(@PathVariable Integer id,
            @Valid @RequestBody CustomScenarioRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.update(id, request), "Cập nhật kịch bản thành công"));
    }

    @Operation(summary = "Xoá kịch bản", description = "Xoá mềm: báo cáo của các phiên cũ vẫn xem được.")
    @DeleteMapping("/speaking-scenarios/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Integer id) {
        service.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Xoá kịch bản thành công"));
    }

    @Operation(summary = "AI gợi ý kịch bản", description = """
            Hoàn thiện form người học đang nhập. Không lưu gì; kết quả "suggestion" có cùng dạng với body tạo \
            kịch bản. Mỗi lần gọi trừ 1 lượt AI trong ngày.""")
    @PostMapping("/speaking-scenarios/suggest")
    @RateLimitedAi
    public ResponseEntity<ApiResponse<ScenarioSuggestResponse>> suggest(@Valid @RequestBody ScenarioSuggestRequest request) {
        return ResponseEntity.ok(ApiResponse.success(service.suggest(request)));
    }

    @Operation(summary = "Lượt AI đã dùng hôm nay và giới hạn của gói")
    @GetMapping("/ai-usage")
    public ResponseEntity<ApiResponse<AiUsageResponse>> aiUsage() {
        return ResponseEntity.ok(ApiResponse.success(service.usage()));
    }
}
