package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorMessageResponse {
    private Long id;
    private Long conversationId;
    private TutorMessageRole role;
    private TutorMessageMode mode;
    private Long documentId;
    /** For a STREAMING answer, the part written so far; tutor.done brings the final text. */
    private String content;
    /** {@code [{n, sourceType, sourceId, courseId?, title, page?}]}. */
    private JsonNode citations;
    /** {@code [{type, id, label, courseId?, page?}]}. */
    private JsonNode actions;
    private TutorMessageStatus status;
    private LocalDateTime createdAt;
}
