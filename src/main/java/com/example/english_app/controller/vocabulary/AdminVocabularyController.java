package com.example.english_app.controller.vocabulary;

import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.vocabulary.VocabularyGenerationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/vocabularies")
@RequiredArgsConstructor
@Validated
@Tag(name = "Admin Vocabulary", description = "API for managing vocabularies")
public class AdminVocabularyController {

    private final VocabularyGenerationService vocabularyGenerationService;

    @Operation(summary = "Generate vocabulary", description = """
            Sinh nội dung, ảnh và phát âm bằng AI rồi lưu từ ở trạng thái DRAFT. Trả về khi cả ảnh và audio đã có \
            link Cloudinary.""")
    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN') or hasRole('TEACHER')")
    public ResponseEntity<VocabularyResponse> generateVocabulary(
            @RequestParam
            @NotBlank(message = "Không được để trống từ vựng")
            @Size(max = 100, message = "Từ vựng tối đa 100 ký tự")
            @Pattern(regexp = "[\\p{L} '\\-.]+", message = "Từ vựng chỉ gồm chữ cái, khoảng trắng, ', - và .")
            String word,
            @RequestParam Short topicId,
            @RequestParam CefrLevel cefr) {
        return ResponseEntity.ok(vocabularyGenerationService.generate(word, topicId, cefr));
    }
}
