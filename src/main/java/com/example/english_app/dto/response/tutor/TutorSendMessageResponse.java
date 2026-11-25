package com.example.english_app.dto.response.tutor;

import com.example.english_app.entity.enums.TutorMessageStatus;

/** The answer arrives as tutor.* events for {@code assistantMessageId}. */
public record TutorSendMessageResponse(Long userMessageId, Long assistantMessageId, TutorMessageStatus status) {
}
