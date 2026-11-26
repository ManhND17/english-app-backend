package com.example.english_app.dto.response.tutor;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorConversationResponse {
    private Long id;
    @Schema(description = "Tên tài liệu hoặc đầu câu hỏi đầu tiên; null khi chưa hỏi gì", nullable = true)
    private String title;
    /** The course material the conversation is about; null for a free conversation or a deleted material. */
    @Schema(description = "Tài liệu khóa học gắn với hội thoại; null khi hỏi tự do", nullable = true)
    private TutorDocumentResponse document;
    @Schema(description = "true khi tài liệu khóa học của hội thoại đã bị xóa: vẫn xem được lịch sử, gửi câu hỏi mới "
            + "trả 404 mã 9505")
    private boolean documentRemoved;
    @Schema(description = "File đã gửi vào hội thoại; null ở danh sách hội thoại, có ở chi tiết", nullable = true)
    private List<TutorDocumentResponse> attachments;
    @Schema(description = "Giờ Việt Nam, không có offset", example = "2026-11-26T09:15:30")
    private LocalDateTime createdAt;
    @Schema(description = "Lần hoạt động gần nhất; danh sách sắp theo trường này", example = "2026-11-26T09:20:02")
    private LocalDateTime updatedAt;
}
