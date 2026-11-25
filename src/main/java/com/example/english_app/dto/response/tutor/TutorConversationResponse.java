package com.example.english_app.dto.response.tutor;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorConversationResponse {
    private Long id;
    private String title;
    /** The course material the conversation is about; null for a free conversation or a deleted material. */
    private TutorDocumentResponse document;
    private List<TutorDocumentResponse> attachments;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
