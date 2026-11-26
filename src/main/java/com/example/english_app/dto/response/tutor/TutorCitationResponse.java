package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorPageUnit;
import com.example.english_app.repository.tutor.KbSourceType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Nguồn được trích bằng [n] trong content")
public record TutorCitationResponse(
        @Schema(description = "Số trong ngoặc vuông ở content", example = "1") int n,
        KbSourceType sourceType,
        @Schema(description = "Id dùng để mở màn hình, không phải id câu hỏi: id bài luyện, điểm ngữ pháp, từ vựng; "
                + "materialId với MATERIAL; id tài liệu (documentId) với ATTACHMENT", example = "345")
        long sourceId,
        @Schema(description = "Chỉ có với MATERIAL", nullable = true) Long courseId,
        String title,
        @Schema(description = "Vị trí đầu của đoạn được trích, theo unit; không có khi nguồn không chia trang",
                nullable = true)
        Integer page,
        @Schema(description = "Đơn vị của page: PAGE (PDF), SLIDE (PPTX), SHEET (XLSX), SECTION (DOCX, TXT tự chia "
                + "đoạn); có khi có page", nullable = true)
        TutorPageUnit unit) {

    /** The stored JSON array as typed items; empty when the answer has none or failed. */
    public static List<TutorCitationResponse> list(JsonNode stored, ObjectMapper mapper) {
        return stored == null || !stored.isArray() ? List.of()
                : List.of(mapper.convertValue(stored, TutorCitationResponse[].class));
    }
}
