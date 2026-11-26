package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.realtime.RealtimePublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** The tutor.* payloads are part of the mobile contract (docs/ai_tutor/realtime-tutor.md). */
class TutorEventsTest {

    private static final TutorEvents.Target TARGET = new TutorEvents.Target(5, 40, 99);

    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final TutorEvents events = new TutorEvents(realtime);
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void doneCarriesTheWholeFinalState() {
        ArrayNode citations = mapper.createArrayNode();
        citations.addObject().put("n", 1).put("sourceType", "GRAMMAR_POINT").put("sourceId", 12).put("title", "PP");
        ArrayNode actions = mapper.createArrayNode();

        events.done(TARGET, TutorMessageStatus.COMPLETED, "Dùng have/has + V3 [1].", citations, actions, 900, 120);

        Map<String, Object> data = sent("tutor.done");
        assertThat(data.keySet()).containsExactly("messageId", "conversationId", "status", "content", "citations",
                "actions", "inputTokens", "outputTokens");
        assertThat(data).containsEntry("messageId", 99L).containsEntry("conversationId", 40L)
                .containsEntry("status", "COMPLETED").containsEntry("citations", citations)
                .containsEntry("actions", actions);
    }

    @Test
    void errorIsTerminalAndKeepsThePartAlreadyWritten() {
        events.error(TARGET, ErrorCode.TUTOR_AI_UNAVAILABLE, null);

        Map<String, Object> data = sent("tutor.error");
        assertThat(data.keySet()).containsExactly("messageId", "conversationId", "status", "code", "message",
                "content");
        assertThat(data).containsEntry("status", "FAILED").containsEntry("code", 9504).containsEntry("content", "");
    }

    @Test
    void deltaIsNumberedAndNamesTheConversation() {
        events.delta(TARGET, 3, "perfect");

        assertThat(sent("tutor.delta")).containsExactly(Map.entry("messageId", 99L),
                Map.entry("conversationId", 40L), Map.entry("seq", 3), Map.entry("text", "perfect"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> sent(String type) {
        ArgumentCaptor<Object> data = ArgumentCaptor.forClass(Object.class);
        verify(realtime).sendToUser(eq(5L), eq(type), data.capture());
        return (Map<String, Object>) data.getValue();
    }
}
