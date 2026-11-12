package com.example.english_app.dto.chat;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Result of uploading a chat attachment: its public URL plus the metadata the UI needs to render it. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatAttachmentResponse {
    private String url;
    private String name;
    /** IMAGE, VIDEO, AUDIO or FILE. */
    private String type;
    private Long size;
}
