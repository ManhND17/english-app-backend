package com.example.english_app.service.tutor;

import com.example.english_app.service.tutor.TutorLlmClient.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TutorLlmClientTest {

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void openAiStreamCollectsTextAndUsage() throws Exception {
        List<String> pieces = new ArrayList<>();

        Result result = TutorLlmClient.readOpenAiStream(sse(
                "{\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":\"\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"Present \"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\"perfect [1].\"},\"finish_reason\":null}]}",
                "{\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}",
                "{\"choices\":[],\"usage\":{\"prompt_tokens\":635,\"completion_tokens\":61}}",
                "[DONE]"), pieces::add, json);

        assertThat(pieces).containsExactly("Present ", "perfect [1].");
        assertThat(result.text()).isEqualTo("Present perfect [1].");
        assertThat(result.inputTokens()).isEqualTo(635);
        assertThat(result.outputTokens()).isEqualTo(61);
        assertThat(result.stopped()).isFalse();
    }

    @Test
    void cancellingStopsReadingTheStream() throws Exception {
        Result result = TutorLlmClient.readOpenAiStream(sse(
                "{\"choices\":[{\"delta\":{\"content\":\"One\"}}]}",
                "{\"choices\":[{\"delta\":{\"content\":\" two\"}}]}"), piece -> false, json);

        assertThat(result.stopped()).isTrue();
        assertThat(result.text()).isEqualTo("One");
    }

    @Test
    void aFilteredAnswerIsAnError() {
        assertThatThrownBy(() -> TutorLlmClient.readOpenAiStream(sse(
                "{\"choices\":[{\"delta\":{\"content\":\"Partial\"}}]}",
                "{\"choices\":[{\"delta\":{},\"finish_reason\":\"content_filter\"}]}",
                "[DONE]"), piece -> true, json))
                .isInstanceOf(TutorAiException.class)
                .hasMessageContaining("content_filter");
    }

    @Test
    void geminiStreamSkipsThoughtsAndCountsThemAsOutput() throws Exception {
        Result result = TutorLlmClient.readGeminiStream(sse(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"thinking\",\"thought\":true}]}}]}",
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Since + mốc thời gian.\"}]},"
                        + "\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":23,"
                        + "\"candidatesTokenCount\":10,\"thoughtsTokenCount\":5}}"), piece -> true, json);

        assertThat(result.text()).isEqualTo("Since + mốc thời gian.");
        assertThat(result.outputTokens()).isEqualTo(15);
    }

    private static InputStream sse(String... events) {
        StringBuilder body = new StringBuilder();
        for (String event : events) {
            body.append("data: ").append(event).append("\n\n");
        }
        return new ByteArrayInputStream(body.toString().getBytes(StandardCharsets.UTF_8));
    }
}
