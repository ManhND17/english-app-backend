package com.example.english_app.controller.ipa;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.ipa.IpaMediaGeneratorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/ipa/media")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin IPA Media", description = "Quản lý và tự động tạo file âm thanh IPA qua Azure")
public class AdminIpaMediaController {

    private final IpaMediaGeneratorService ipaMediaGeneratorService;

    public record GenerateWordAudioRequest(String word, String accent, String gender) {}

    @Operation(summary = "Tự động sinh âm thanh mẫu bằng Azure TTS và lưu lên Azure Blob Storage")
    @PostMapping("/auto-generate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> autoGenerateAudio(
            @RequestParam(defaultValue = "false") boolean overwriteAll) {
        Map<String, Object> result = ipaMediaGeneratorService.generateAllIpaAudio(overwriteAll);
        return ResponseEntity.ok(ApiResponse.success(result, (String) result.get("message")));
    }

    @Operation(summary = "Sinh âm thanh phát âm từ vựng theo giọng US/UK, Nam/Nữ và trả về link lưu trữ")
    @PostMapping("/generate-word")
    public ResponseEntity<ApiResponse<IpaMediaGeneratorService.GeneratedWordAudio>> generateWordAudio(
            @RequestBody GenerateWordAudioRequest request) {
        if (request == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Dữ liệu yêu cầu không hợp lệ");
        }
        IpaMediaGeneratorService.GeneratedWordAudio result = ipaMediaGeneratorService.generateWordAudio(
                request.word(), request.accent(), request.gender());
        return ResponseEntity.ok(ApiResponse.success(result, "Sinh audio từ vựng thành công"));
    }
}
