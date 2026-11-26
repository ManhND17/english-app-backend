package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorFileType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TutorDocumentResponse {
    @Schema(description = "Id tài liệu (documentId), dùng cho SUMMARY và GET /tutor/documents/{id}")
    private Long id;
    private TutorDocumentKind kind;
    @Schema(description = "Chỉ có với MATERIAL", nullable = true)
    private Long materialId;
    @Schema(description = "Chỉ có với MATERIAL", nullable = true)
    private Long courseId;
    @Schema(description = "Chỉ có với ATTACHMENT", nullable = true)
    private Long conversationId;
    private String title;
    private TutorFileType fileType;
    @Schema(description = "Chỉ hỏi/tóm tắt được khi READY; NO_TEXT và FAILED là trạng thái cuối")
    private TutorDocumentStatus status;
    @Schema(description = "Số trang/slide/đoạn đã đọc; null khi chưa đọc xong", nullable = true)
    private Integer pageCount;
    @Schema(description = "true khi tài liệu dài quá giới hạn và chỉ phần đầu được dùng", nullable = true)
    private Boolean truncated;
    @Schema(description = "Đã có bản tóm tắt dùng lại được (tóm tắt lại sẽ nhanh)")
    private Boolean hasSummary;
    @Schema(description = "Lúc file đính kèm bị xóa; null với MATERIAL", nullable = true)
    private LocalDateTime expiresAt;
}
