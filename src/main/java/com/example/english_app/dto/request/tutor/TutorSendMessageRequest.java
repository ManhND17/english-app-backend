package com.example.english_app.dto.request.tutor;

import com.example.english_app.entity.enums.TutorMessageMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TutorSendMessageRequest {

    /** Required for ASK; checked against tutor.max-message-chars (9501), which GET /tutor/config reports. */
    @Schema(description = "Bắt buộc với ASK, bỏ qua với SUMMARY. Tối đa maxMessageChars của GET /tutor/config "
            + "(mặc định 1000); dài hơn trả 9501", maxLength = 1000, example = "Khi nào dùng present perfect?")
    private String content;

    @Schema(description = "Mặc định ASK", defaultValue = "ASK")
    private TutorMessageMode mode;

    /** SUMMARY: the attachment or material to summarize when the conversation is not about one material. */
    @Schema(description = "Chỉ dùng với SUMMARY: file đính kèm hoặc tài liệu cần tóm tắt; bỏ trống thì tóm tắt "
            + "tài liệu gắn với hội thoại", nullable = true)
    @Positive(message = "Tài liệu không hợp lệ")
    private Long documentId;

    @Schema(description = "Chỉ dùng với ASK của học viên; bỏ trống khi hỏi trong chat", nullable = true)
    @Valid
    private TutorMessageContext context;

    @Schema(description = "Client tự sinh (vd UUID), giữ nguyên khi gửi lại để không bị trả lời hai lần",
            minLength = 8, maxLength = 90, pattern = "[A-Za-z0-9_-]+", example = "3f1c2a9e-5b7d-4e21-9a0c-8d6f4b2e1a77")
    @NotBlank(message = "Thiếu mã tin nhắn")
    @Size(min = 8, max = 90, message = "Mã tin nhắn phải dài 8–90 ký tự")
    @Pattern(regexp = "[A-Za-z0-9_-]+", message = "Mã tin nhắn chỉ gồm chữ, số, '-' và '_'")
    private String clientMessageId;
}
