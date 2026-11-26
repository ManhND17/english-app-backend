package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorActionType;
import com.example.english_app.entity.enums.TutorPageUnit;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Bước tiếp theo gợi ý dưới câu trả lời (tối đa 2)")
public record TutorActionResponse(
        TutorActionType type,
        @Schema(description = "Id màn hình cần mở theo type", example = "345") long id,
        @Schema(example = "Luyện 10 câu Present perfect") String label,
        @Schema(description = "Chỉ có với OPEN_MATERIAL", nullable = true) Long courseId,
        @Schema(description = "Chỉ có với OPEN_MATERIAL khi chỉ tới một vị trí", nullable = true) Integer page,
        @Schema(description = "Đơn vị của page; có khi có page", nullable = true) TutorPageUnit unit) {

    public static List<TutorActionResponse> list(JsonNode stored, ObjectMapper mapper) {
        return stored == null || !stored.isArray() ? List.of()
                : List.of(mapper.convertValue(stored, TutorActionResponse[].class));
    }
}
