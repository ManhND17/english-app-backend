package com.example.english_app.dto.request.vocabulary;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** One line of an import file, written by tools/vocab-pipeline. */
public record VocabularyImportRow(
        @NotBlank(message = "Thiếu từ vựng")
        @Size(max = 150, message = "Từ vựng tối đa 150 ký tự")
        @Pattern(regexp = "[\\p{L} '\\-.]+", message = "Từ vựng chỉ gồm chữ cái, khoảng trắng, ', - và .")
        String word,
        @Size(max = 100, message = "Từ loại tối đa 100 ký tự")
        String partOfSpeech,
        @NotNull(message = "Thiếu trình độ CEFR")
        CefrLevel cefrLevel,
        @NotBlank(message = "Thiếu phiên âm IPA")
        @Size(max = 300, message = "Phiên âm tối đa 300 ký tự")
        String ipaTranscription,
        @NotBlank(message = "Thiếu nghĩa tiếng Việt")
        @Size(max = 2000, message = "Nghĩa tiếng Việt tối đa 2000 ký tự")
        String definitionVi,
        @NotNull(message = "Thiếu chủ đề")
        Short topicId,
        @NotEmpty(message = "Cần ít nhất một câu ví dụ")
        @Size(max = 5, message = "Tối đa 5 câu ví dụ")
        List<@Valid @NotNull Example> exampleSentences,
        @Size(max = 10, message = "Tối đa 10 cụm từ")
        List<@Valid @NotNull Collocation> collocations,
        @Size(max = 1000, message = "Ghi chú sắc thái tối đa 1000 ký tự")
        String nuanceNote,
        @Size(max = 10, message = "Quá nhiều cờ chất lượng")
        Set<@NotNull VocabularyQualityFlag> qualityFlags,
        @Size(max = 20, message = "Quá nhiều mục ghi nguồn")
        Map<@NotBlank String, @NotBlank String> attribution) {

    public record Example(
            @NotBlank(message = "Câu ví dụ không được trống")
            @Size(max = 500, message = "Câu ví dụ tối đa 500 ký tự")
            String sentence,
            @Size(max = 500, message = "Bản dịch câu ví dụ tối đa 500 ký tự")
            String translationVi) {
    }

    public record Collocation(
            @NotBlank(message = "Cụm từ không được trống")
            @Size(max = 200, message = "Cụm từ tối đa 200 ký tự")
            String phrase,
            @Size(max = 300, message = "Nghĩa cụm từ tối đa 300 ký tự")
            String meaningVi) {
    }
}
