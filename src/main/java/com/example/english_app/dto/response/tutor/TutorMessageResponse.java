package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorMessageStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorMessageResponse {
    private Long id;
    private Long conversationId;
    private TutorMessageRole role;
    private TutorMessageMode mode;
    @Schema(description = "Tài liệu được tóm tắt/hỏi trong lượt này", nullable = true)
    private Long documentId;
    @Schema(description = "Markdown đơn giản. Với câu trả lời STREAMING là phần đã lưu (có thể chậm hơn delta "
            + "tới ~2 giây); bản cuối đến qua tutor.done. Không nối delta vào chuỗi này")
    private String content;
    @Schema(description = "Luôn là mảng; rỗng với câu hỏi, câu trả lời đang viết hoặc lỗi")
    private List<TutorCitationResponse> citations;
    @Schema(description = "Luôn là mảng; rỗng với câu hỏi, câu trả lời đang viết hoặc lỗi")
    private List<TutorActionResponse> actions;
    private TutorMessageStatus status;
    @Schema(description = "Giờ Việt Nam, không có offset", example = "2026-11-26T09:15:30")
    private LocalDateTime createdAt;
}
