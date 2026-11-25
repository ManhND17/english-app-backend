package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorFileType;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorDocumentResponse {
    private Long id;
    private TutorDocumentKind kind;
    private Long materialId;
    private Long courseId;
    private Long conversationId;
    private String title;
    private TutorFileType fileType;
    private TutorDocumentStatus status;
    private Integer pageCount;
    private Boolean truncated;
    private Boolean hasSummary;
    private LocalDateTime expiresAt;
}
