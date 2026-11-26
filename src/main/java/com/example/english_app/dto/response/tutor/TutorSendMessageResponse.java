package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorMessageStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** The answer arrives as tutor.* events for {@code assistantMessageId}. */
public record TutorSendMessageResponse(
        Long userMessageId,
        @Schema(description = "Id câu trả lời; các sự kiện tutor.* mang messageId này") Long assistantMessageId,
        @Schema(description = "STREAMING khi vừa gửi; khi gửi lại cùng clientMessageId là trạng thái hiện tại của "
                + "câu trả lời cũ")
        TutorMessageStatus status) {
}
