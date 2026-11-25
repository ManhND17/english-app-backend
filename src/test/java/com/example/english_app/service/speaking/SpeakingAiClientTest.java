package com.example.english_app.service.speaking;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class SpeakingAiClientTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer server;
    private SpeakingAiClient client;

    @BeforeEach
    void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        client = new SpeakingAiClient(new SpeakingJson(mapper));
        ReflectionTestUtils.setField(client, "provider", "openai");
        ReflectionTestUtils.setField(client, "apiKey", "test-only");
        ReflectionTestUtils.setField(client, "model", "test-model");
        ReflectionTestUtils.setField(client, "baseUrl", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void close() {
        server.stop(0);
        client.close();
    }

    private void response(String body) {
        server.createContext("/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @Test
    void streamsActualProviderDeltas() throws Exception {
        response(
                "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\ndata: {\"choices\":[{\"delta\":{\"content\":\" there!\"}}]}\n\ndata: [DONE]\n\n");
        var chunks = new ArrayList<String>();
        String text = client.reply(mapper.readTree("{}"), List.of(), chunks::add);
        assertThat(text).isEqualTo("Hello there!");
        assertThat(chunks).contains("Hello", "Hello there!");
    }

    @Test
    void replyIsCleanedForTextToSpeechBeforeItIsStored() throws Exception {
        response("data: {\"choices\":[{\"delta\":{\"content\":\"*smiles* **Great!** \\ud83d\\ude00 What would you like?\"}}]}\n\n"
                + "data: [DONE]\n\n");
        var chunks = new ArrayList<String>();

        String text = client.reply(mapper.readTree("{}"), List.of(), chunks::add);

        assertThat(text).isEqualTo("Great! What would you like?");
        assertThat(chunks).last().isEqualTo("Great! What would you like?");
    }

    @Test
    void markdownOnlyReplyIsAFailureNotAnEmptyTurn() {
        response("data: {\"choices\":[{\"delta\":{\"content\":\"*waves*\"}}]}\n\ndata: [DONE]\n\n");
        assertThatThrownBy(() -> client.reply(mapper.readTree("{}"), List.of(), ignored -> {
        })).isInstanceOf(java.io.IOException.class);
    }

    @Test
    void promptCarriesGoalsAndALengthForTheLevel() throws Exception {
        String a2 = SpeakingAiClient.replyInstructions(mapper.readTree("""
                {"persona":"Alex, a barista","context":"a cafe in New York","prompt":"Be friendly",
                 "cefr":"A2","goal":"Order a drink; Ask for the price"}"""));
        assertThat(a2).contains("You are Alex, a barista in this situation: a cafe in New York")
                .contains("1. Order a drink\n2. Ask for the price")
                .contains("1-3 short sentences, at most 25 words in total")
                .contains("You lead the conversation")
                .contains("text-to-speech")
                .doesNotContain("%s");

        String b2 = SpeakingAiClient.replyInstructions(mapper.readTree("{\"cefr\":\"B2\",\"goal\":\"\"}"));
        assertThat(b2).contains("at most 45 words in total").contains("(no specific goals)");
    }

    @Test
    void cleanupKeepsNormalSentences() {
        assertThat(SpeakingAiClient.spokenText("It costs 5 dollars.\n\nAnything else?"))
                .isEqualTo("It costs 5 dollars.\n\nAnything else?");
        assertThat(SpeakingAiClient.spokenText("- First option\n- Second option"))
                .isEqualTo("First option\nSecond option");
    }

    @Test
    void incompleteStreamIsNotAcceptedAsSuccess() {
        response("data: {\"choices\":[{\"delta\":{\"content\":\"partial\"}}]}\n\n");
        assertThatThrownBy(() -> client.reply(mapper.readTree("{}"), List.of(), ignored -> {
        })).isInstanceOf(java.io.IOException.class);
    }

    @Test
    void acceptsNoCorrectionsForCorrectSentence() throws Exception {
        SpeakingAiClient.validateCorrections(mapper.readTree("{\"grammar_errors\":[],\"vocabulary_suggestions\":[]}"),
                "I went yesterday.");
    }

    @Test
    void rejectsInventedOrUnchangedCorrection() throws Exception {
        var invalid = mapper.readTree(
                "{\"grammar_errors\":[{\"original\":\"I go\",\"correction\":\"I went\",\"explanation\":\"Past tense\"}],\"vocabulary_suggestions\":[]}");
        assertThatThrownBy(() -> SpeakingAiClient.validateCorrections(invalid, "I went yesterday."))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void geminiTranscriptionAsksForMinimalThinkingAndFallsBackWhenTheModelRejectsIt() throws Exception {
        var bodies = new ArrayList<String>();
        server.createContext("/models/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            bodies.add(body);
            byte[] bytes = body.contains("thinkingConfig")
                    ? "{\"error\":{\"code\":400}}".getBytes(StandardCharsets.UTF_8)
                    : "{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"{\\\"text\\\":\\\"hello there\\\"}\"}]}}]}"
                            .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body.contains("thinkingConfig") ? 400 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        ReflectionTestUtils.setField(client, "provider", "gemini");
        ReflectionTestUtils.setField(client, "geminiApiKey", "test-only");
        ReflectionTestUtils.setField(client, "geminiApiUrl",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/models/test:generateContent");

        var first = client.transcribe(new byte[]{1, 2, 3}, "audio/wav");
        var second = client.transcribe(new byte[]{1, 2, 3}, "audio/wav");

        assertThat(first.text()).isEqualTo("hello there");
        assertThat(second.text()).isEqualTo("hello there");
        assertThat(bodies.get(0)).contains("\"thinkingLevel\":\"minimal\"");
        assertThat(bodies.get(1)).doesNotContain("thinkingConfig");
        // Once rejected, the setting is no longer sent.
        assertThat(bodies).hasSize(3);
        assertThat(bodies.get(2)).doesNotContain("thinkingConfig");
    }
}
