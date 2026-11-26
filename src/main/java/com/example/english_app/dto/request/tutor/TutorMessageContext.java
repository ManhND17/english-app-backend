package com.example.english_app.dto.request.tutor;

import com.example.english_app.entity.enums.TutorContextType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
@Schema(description = "Câu hỏi mở từ màn kết quả bài luyện kỹ năng: server tự đọc đề, câu trả lời của học viên, đáp án "
        + "và lời giải của đúng câu đó (không tin dữ liệu từ app)")
public class TutorMessageContext {

    @NotNull(message = "Thiếu loại ngữ cảnh")
    private TutorContextType type;

    @Schema(description = "id lần làm bài đã nộp (GET /skill-exercises/attempts/{attemptId})", example = "812")
    @NotNull(message = "Thiếu lần làm bài")
    @Positive(message = "Lần làm bài không hợp lệ")
    private Long attemptId;

    @Schema(description = "id câu trong bài", example = "4410")
    @NotNull(message = "Thiếu câu hỏi trong bài")
    @Positive(message = "Câu hỏi trong bài không hợp lệ")
    private Long itemId;
}
