package com.example.english_app.dto.request.tutor;

import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class TutorCreateConversationRequest {

    /** A course material to ask about; omitted for a free conversation. */
    @Positive(message = "Tài liệu không hợp lệ")
    private Long materialId;
}
