package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record TutorConfigResponse(
        @Schema(description = "false: mọi API gia sư khác trả 503 mã 9512; ẩn hoặc khóa lối vào gia sư") boolean enabled,
        @Schema(description = "Độ dài tối đa của content khi hỏi (ASK)", example = "1000") int maxMessageChars,
        @Schema(description = "Câu hỏi mỗi ngày; null = không giới hạn", nullable = true) Integer dailyLimit,
        Attachment attachment) {

    @Schema(name = "TutorAttachmentConfig")
    public record Attachment(
            @Schema(description = "Loại file được gửi vào hội thoại") List<TutorFileType> fileTypes,
            @Schema(example = "10485760") long maxBytes,
            @Schema(example = "3") int maxPerConversation,
            @Schema(description = "File tự xóa sau số ngày này", example = "7") long retentionDays) {
    }
}
