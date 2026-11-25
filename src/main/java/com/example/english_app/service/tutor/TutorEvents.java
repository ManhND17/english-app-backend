package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.realtime.RealtimePublisher;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * tutor.* events on the existing realtime channel (design §5.2). They may reach the client out of order, so every
 * delta carries a sequence number and tutor.done carries the whole final text.
 */
@Component
@RequiredArgsConstructor
public class TutorEvents {

    private final RealtimePublisher realtime;

    public void delta(long userId, long messageId, int seq, String text) {
        realtime.sendToUser(userId, "tutor.delta", Map.of("messageId", messageId, "seq", seq, "text", text));
    }

    public void citations(long userId, long messageId, JsonNode items) {
        realtime.sendToUser(userId, "tutor.citations", Map.of("messageId", messageId, "items", items));
    }

    public void actions(long userId, long messageId, JsonNode items) {
        realtime.sendToUser(userId, "tutor.actions", Map.of("messageId", messageId, "items", items));
    }

    public void done(long userId, long messageId, TutorMessageStatus status, String content, Integer inputTokens,
            Integer outputTokens) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("messageId", messageId);
        data.put("status", status.name());
        data.put("content", content);
        data.put("inputTokens", inputTokens);
        data.put("outputTokens", outputTokens);
        realtime.sendToUser(userId, "tutor.done", data);
    }

    public void error(long userId, long messageId, ErrorCode code) {
        realtime.sendToUser(userId, "tutor.error",
                Map.of("messageId", messageId, "code", code.getCode(), "message", code.getMessage()));
    }

    public void document(long userId, long documentId, TutorDocumentStatus status, Integer pageCount,
            boolean truncated) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("documentId", documentId);
        data.put("status", status.name());
        data.put("pageCount", pageCount);
        data.put("truncated", truncated);
        realtime.sendToUser(userId, "tutor.document", data);
    }
}
