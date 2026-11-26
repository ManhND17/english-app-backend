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
 * delta carries a sequence number, and each answer ends with exactly one tutor.done or tutor.error that carries the
 * whole final state: text, citations and actions.
 */
@Component
@RequiredArgsConstructor
public class TutorEvents {

    private final RealtimePublisher realtime;

    /** Who receives the events of one answer, and which answer they are about. */
    public record Target(long userId, long conversationId, long messageId) {
    }

    public void delta(Target target, int seq, String text) {
        Map<String, Object> data = base(target);
        data.put("seq", seq);
        data.put("text", text);
        realtime.sendToUser(target.userId(), "tutor.delta", data);
    }

    public void citations(Target target, JsonNode items) {
        Map<String, Object> data = base(target);
        data.put("items", items);
        realtime.sendToUser(target.userId(), "tutor.citations", data);
    }

    public void actions(Target target, JsonNode items) {
        Map<String, Object> data = base(target);
        data.put("items", items);
        realtime.sendToUser(target.userId(), "tutor.actions", data);
    }

    /** COMPLETED or CANCELLED; citations and actions are arrays, possibly empty. */
    public void done(Target target, TutorMessageStatus status, String content, JsonNode citations, JsonNode actions,
            Integer inputTokens, Integer outputTokens) {
        Map<String, Object> data = base(target);
        data.put("status", status.name());
        data.put("content", content);
        data.put("citations", citations);
        data.put("actions", actions);
        data.put("inputTokens", inputTokens);
        data.put("outputTokens", outputTokens);
        realtime.sendToUser(target.userId(), "tutor.done", data);
    }

    /** The answer is FAILED; {@code content} is the part written before the failure, possibly empty. */
    public void error(Target target, ErrorCode code, String content) {
        Map<String, Object> data = base(target);
        data.put("status", TutorMessageStatus.FAILED.name());
        data.put("code", code.getCode());
        data.put("message", code.getMessage());
        data.put("content", content == null ? "" : content);
        realtime.sendToUser(target.userId(), "tutor.error", data);
    }

    public void document(long userId, long documentId, Long conversationId, TutorDocumentStatus status,
            Integer pageCount, boolean truncated) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("documentId", documentId);
        data.put("conversationId", conversationId);
        data.put("status", status.name());
        data.put("pageCount", pageCount);
        data.put("truncated", truncated);
        realtime.sendToUser(userId, "tutor.document", data);
    }

    private static Map<String, Object> base(Target target) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("messageId", target.messageId());
        data.put("conversationId", target.conversationId());
        return data;
    }
}
