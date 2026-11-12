package com.example.english_app.dto.chat;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendMessageRequest {

    @NotNull(message = "clientMessageId không được để trống")
    private UUID clientMessageId;

    private String content;

    private String attachmentUrl;

    private String attachmentName;

    private String attachmentType;

    private Long attachmentSize;

    /** Id of the message being replied to, in the same conversation. */
    private Long replyToId;
}

