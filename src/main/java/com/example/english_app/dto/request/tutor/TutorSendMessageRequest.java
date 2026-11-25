package com.example.english_app.dto.request.tutor;

import com.example.english_app.entity.enums.TutorMessageMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TutorSendMessageRequest {

    /** Required for ASK; the length limit is checked against tutor.max-message-chars. */
    @Size(max = 4000, message = "Câu hỏi quá dài")
    private String content;

    /** ASK (default) or SUMMARY. */
    private TutorMessageMode mode;

    /** SUMMARY: the attachment or material to summarize when the conversation is not about one material. */
    @Positive(message = "Tài liệu không hợp lệ")
    private Long documentId;

    @NotBlank(message = "Thiếu mã tin nhắn")
    @Size(min = 8, max = 90, message = "Mã tin nhắn phải dài 8–90 ký tự")
    @Pattern(regexp = "[A-Za-z0-9_-]+", message = "Mã tin nhắn chỉ gồm chữ, số, '-' và '_'")
    private String clientMessageId;
}
