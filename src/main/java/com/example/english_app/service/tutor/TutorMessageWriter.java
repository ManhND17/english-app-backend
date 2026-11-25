package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Writes of an answer in progress, called from the answering thread (one short transaction each). */
@Service
@RequiredArgsConstructor
public class TutorMessageWriter {

    private final TutorMessageRepository messages;
    private final TutorConversationRepository conversations;

    public record Usage(Integer inputTokens, Integer outputTokens, Integer latencyMs, String model) {
    }

    @Transactional
    public void saveProgress(long messageId, String content) {
        messages.saveProgress(messageId, content, AppTimeZone.now(), TutorMessageStatus.STREAMING);
    }

    /** @return false when the message was already finished, e.g. marked FAILED by the stale-answer job */
    @Transactional
    public boolean finish(long messageId, TutorMessageStatus status, String content, JsonNode citations,
            JsonNode actions, Usage usage) {
        TutorMessage message = messages.findById(messageId).orElse(null);
        if (message == null || message.getStatus() != TutorMessageStatus.STREAMING) {
            return false;
        }
        message.setStatus(status);
        message.setContent(content == null ? "" : content);
        message.setCitations(citations);
        message.setActions(actions);
        if (usage != null) {
            message.setInputTokens(usage.inputTokens());
            message.setOutputTokens(usage.outputTokens());
            message.setLatencyMs(usage.latencyMs());
            message.setModel(usage.model());
        }
        conversations.touch(message.getConversationId(), AppTimeZone.now());
        return true;
    }
}
