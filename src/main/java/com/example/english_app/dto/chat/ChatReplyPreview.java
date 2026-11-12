package com.example.english_app.dto.chat;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Short preview of the message a reply quotes. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatReplyPreview {
    private Long id;
    private Long senderId;
    private String senderName;
    private String content;
    private String attachmentType;
    private String attachmentName;
    private boolean deleted;
}
