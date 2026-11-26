package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.config.TutorProperties.Provider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Streams answers over REST from an OpenAI-compatible chat API (Azure OpenAI) or Gemini, chosen by
 * tutor.answer-provider. No Spring AI: both are called the way speaking practice already calls them.
 */
@Slf4j
@Component
public class TutorLlmClient {

    public record Turn(boolean fromModel, String text) {
    }

    /** How many output tokens a request may use: tutor.max-answer-tokens or tutor.max-summary-tokens. */
    public enum Budget {
        ANSWER,
        SUMMARY
    }

    /** {@code fast} applies the Gemini thinking level, used for answers the user waits on. */
    public record Request(String system, List<Turn> contents, boolean fast, Budget budget) {
    }

    public record Result(String text, Integer inputTokens, Integer outputTokens, boolean stopped) {
    }

    private final TutorProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ScheduledExecutorService timeouts = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "tutor-llm-timeout");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean thinkingRejected = new AtomicBoolean();

    public TutorLlmClient(TutorProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * Streams the answer; {@code onText} receives each new piece and returns false to stop (the user cancelled).
     *
     * @throws TutorAiException when the provider fails, blocks the content or does not finish within {@code timeout}
     */
    public Result stream(Request request, Duration timeout, Predicate<String> onText) {
        boolean openAi = properties.getAnswerProvider() == Provider.OPENAI;
        long deadline = System.nanoTime() + timeout.toNanos();
        HttpResponse<InputStream> response = openAi ? sendOpenAi(request, timeout) : sendGemini(request, timeout);
        AtomicBoolean timedOut = new AtomicBoolean();
        try (InputStream input = response.body()) {
            ScheduledFuture<?> closer = timeouts.schedule(() -> {
                timedOut.set(true);
                closeQuietly(input);
            }, Math.max(1, (deadline - System.nanoTime()) / 1_000_000), TimeUnit.MILLISECONDS);
            try {
                return openAi ? readOpenAiStream(input, onText, objectMapper) : readGeminiStream(input, onText, objectMapper);
            } finally {
                closer.cancel(false);
            }
        } catch (IOException e) {
            if (timedOut.get()) {
                throw new TutorAiException(properties.getAnswerProvider() + " did not finish within " + timeout, e);
            }
            throw new TutorAiException(properties.getAnswerProvider() + " stream failed", e);
        }
    }

    /** The whole answer at once, for background summaries. */
    public Result generate(Request request, Duration timeout) {
        return stream(request, timeout, piece -> true);
    }

    /** Server-sent events of chat/completions with stream_options.include_usage. */
    static Result readOpenAiStream(InputStream input, Predicate<String> onText, ObjectMapper json) throws IOException {
        StringBuilder text = new StringBuilder();
        Integer inputTokens = null;
        Integer outputTokens = null;
        String finish = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).strip();
                if ("[DONE]".equals(data)) {
                    break;
                }
                JsonNode chunk = json.readTree(data);
                if (chunk.has("error")) {
                    throw new TutorAiException("Chat API error: " + chunk.path("error").path("message").asText());
                }
                JsonNode usage = chunk.path("usage");
                if (usage.has("prompt_tokens")) {
                    inputTokens = usage.path("prompt_tokens").asInt();
                    outputTokens = usage.path("completion_tokens").asInt();
                }
                JsonNode choice = chunk.path("choices").path(0);
                String piece = choice.path("delta").path("content").asText("");
                if (!piece.isEmpty()) {
                    text.append(piece);
                    if (!onText.test(piece)) {
                        return new Result(text.toString(), inputTokens, outputTokens, true);
                    }
                }
                if (choice.hasNonNull("finish_reason")) {
                    finish = choice.path("finish_reason").asText();
                }
            }
        }
        if (!"stop".equals(finish) && !"length".equals(finish)) {
            throw new TutorAiException("Chat stream ended with finish_reason=" + finish);
        }
        if (text.isEmpty()) {
            throw new TutorAiException("Chat API returned an empty answer");
        }
        return new Result(text.toString(), inputTokens, outputTokens, false);
    }

    static Result readGeminiStream(InputStream input, Predicate<String> onText, ObjectMapper json) throws IOException {
        StringBuilder text = new StringBuilder();
        Integer inputTokens = null;
        Integer outputTokens = null;
        String finish = "";
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                JsonNode chunk = json.readTree(line.substring(5).strip());
                if (chunk.has("error") || chunk.path("promptFeedback").has("blockReason")) {
                    throw new TutorAiException("Gemini rejected the request");
                }
                JsonNode usage = chunk.path("usageMetadata");
                if (usage.has("promptTokenCount")) {
                    inputTokens = usage.path("promptTokenCount").asInt();
                    outputTokens = usage.path("candidatesTokenCount").asInt(0) + usage.path("thoughtsTokenCount").asInt(0);
                }
                JsonNode candidate = chunk.path("candidates").path(0);
                String piece = geminiText(candidate);
                if (!piece.isEmpty()) {
                    text.append(piece);
                    if (!onText.test(piece)) {
                        return new Result(text.toString(), inputTokens, outputTokens, true);
                    }
                }
                if (candidate.hasNonNull("finishReason")) {
                    finish = candidate.path("finishReason").asText();
                }
            }
        }
        if (!"STOP".equals(finish) && !"MAX_TOKENS".equals(finish)) {
            throw new TutorAiException("Gemini stream ended with finishReason=" + finish);
        }
        if (text.isEmpty()) {
            throw new TutorAiException("Gemini returned an empty answer");
        }
        return new Result(text.toString(), inputTokens, outputTokens, false);
    }

    private static String geminiText(JsonNode candidate) {
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText(""));
            }
        }
        return text.toString();
    }

    private int maxTokens(Request request) {
        return request.budget() == Budget.SUMMARY ? properties.getMaxSummaryTokens() : properties.getMaxAnswerTokens();
    }

    private HttpResponse<InputStream> sendOpenAi(Request request, Duration timeout) {
        TutorProperties.OpenAi openAi = properties.getOpenai();
        requireKey(openAi.getApiKey());
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", request.system()));
        for (Turn turn : request.contents()) {
            messages.add(Map.of("role", turn.fromModel() ? "assistant" : "user", "content", turn.text()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", openAi.getModel());
        body.put("messages", messages);
        body.put("stream", true);
        body.put("stream_options", Map.of("include_usage", true));
        body.put("max_tokens", maxTokens(request));
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(openAi.getBaseUrl() + "/chat/completions"))
                .timeout(timeout)
                .header("Authorization", "Bearer " + openAi.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
        return checked(send(httpRequest));
    }

    private HttpResponse<InputStream> sendGemini(Request request, Duration timeout) {
        TutorProperties.Gemini gemini = properties.getGemini();
        requireKey(gemini.getApiKey());
        boolean withThinking = request.fast() && !thinkingRejected.get()
                && gemini.getAnswerThinkingLevel() != null && !gemini.getAnswerThinkingLevel().isBlank();
        HttpResponse<InputStream> response = send(geminiRequest(request, withThinking, timeout));
        if (response.statusCode() == 400 && withThinking) {
            closeQuietly(response.body());
            if (thinkingRejected.compareAndSet(false, true)) {
                log.warn("Gemini rejected thinkingLevel={}; tutor answers are sent without it until restart",
                        gemini.getAnswerThinkingLevel());
            }
            response = send(geminiRequest(request, false, timeout));
        }
        return checked(response);
    }

    private HttpRequest geminiRequest(Request request, boolean withThinking, Duration timeout) {
        TutorProperties.Gemini gemini = properties.getGemini();
        List<Map<String, Object>> contents = new ArrayList<>();
        for (Turn turn : request.contents()) {
            contents.add(Map.of(
                    "role", turn.fromModel() ? "model" : "user",
                    "parts", List.of(Map.of("text", turn.text()))));
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("responseMimeType", "text/plain");
        if (withThinking) {
            config.put("thinkingConfig", Map.of("thinkingLevel", gemini.getAnswerThinkingLevel()));
            // Gemini counts thinking tokens in this budget, so it is set only where thinking is kept minimal.
            config.put("maxOutputTokens", maxTokens(request));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))));
        body.put("contents", contents);
        body.put("generationConfig", config);
        return HttpRequest.newBuilder(URI.create(
                        gemini.getApiBaseUrl() + "/models/" + gemini.getModel() + ":streamGenerateContent?alt=sse"))
                .timeout(timeout)
                .header("x-goog-api-key", gemini.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body)))
                .build();
    }

    private void requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new TutorAiException("No API key configured for " + properties.getAnswerProvider() + " answers");
        }
    }

    private String json(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new TutorAiException("Cannot encode the answer request", e);
        }
    }

    private HttpResponse<InputStream> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new TutorAiException(properties.getAnswerProvider() + " request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException(properties.getAnswerProvider() + " request interrupted", e);
        }
    }

    private HttpResponse<InputStream> checked(HttpResponse<InputStream> response) {
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return response;
        }
        String body;
        try (InputStream input = response.body()) {
            body = new String(input.readNBytes(500), StandardCharsets.UTF_8);
        } catch (IOException e) {
            body = "";
        }
        throw new TutorAiException(properties.getAnswerProvider() + " returned HTTP " + response.statusCode() + ": "
                + body);
    }

    private static void closeQuietly(InputStream input) {
        try {
            input.close();
        } catch (IOException ignored) {
            // The reader thread sees the closed stream and reports the timeout.
        }
    }

    @PreDestroy
    public void close() {
        timeouts.shutdownNow();
    }
}
