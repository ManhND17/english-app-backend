package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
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

/** Gemini generateContent over REST, the way speaking practice already calls it (no Spring AI). */
@Slf4j
@Component
public class TutorLlmClient {

    public record Turn(boolean fromModel, String text) {
    }

    /** {@code fast} applies the configured thinking level, used for answers the user waits on. */
    public record Request(String system, List<Turn> contents, boolean fast) {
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
     * @throws TutorAiException when Gemini fails, blocks the content or does not finish within {@code timeout}
     */
    public Result stream(Request request, Duration timeout, Predicate<String> onText) {
        long deadline = System.nanoTime() + timeout.toNanos();
        HttpResponse<InputStream> response = send(request, timeout);
        AtomicBoolean timedOut = new AtomicBoolean();
        try (InputStream input = response.body()) {
            ScheduledFuture<?> closer = timeouts.schedule(() -> {
                timedOut.set(true);
                closeQuietly(input);
            }, Math.max(1, (deadline - System.nanoTime()) / 1_000_000), TimeUnit.MILLISECONDS);
            try {
                return readStream(input, onText);
            } finally {
                closer.cancel(false);
            }
        } catch (IOException e) {
            if (timedOut.get()) {
                throw new TutorAiException("Gemini did not finish within " + timeout, e);
            }
            throw new TutorAiException("Gemini stream failed", e);
        }
    }

    /** The whole answer at once, for background summaries. */
    public Result generate(Request request, Duration timeout) {
        return stream(request, timeout, piece -> true);
    }

    private Result readStream(InputStream input, Predicate<String> onText) throws IOException {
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
                JsonNode chunk = objectMapper.readTree(line.substring(5).strip());
                if (chunk.has("error") || chunk.path("promptFeedback").has("blockReason")) {
                    throw new TutorAiException("Gemini rejected the request");
                }
                JsonNode usage = chunk.path("usageMetadata");
                if (usage.has("promptTokenCount")) {
                    inputTokens = usage.path("promptTokenCount").asInt();
                    outputTokens = usage.path("candidatesTokenCount").asInt(0) + usage.path("thoughtsTokenCount").asInt(0);
                }
                JsonNode candidate = chunk.path("candidates").path(0);
                String piece = visibleText(candidate);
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

    private static String visibleText(JsonNode candidate) {
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText(""));
            }
        }
        return text.toString();
    }

    private HttpResponse<InputStream> send(Request request, Duration timeout) {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new TutorAiException("Tutor Gemini API key is not configured");
        }
        boolean withThinking = request.fast() && !thinkingRejected.get()
                && properties.getAnswerThinkingLevel() != null && !properties.getAnswerThinkingLevel().isBlank();
        try {
            HttpResponse<InputStream> response = http.send(httpRequest(request, withThinking, timeout),
                    HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 400 && withThinking) {
                response.body().close();
                if (thinkingRejected.compareAndSet(false, true)) {
                    log.warn("Gemini rejected thinkingLevel={}; tutor answers are sent without it until restart",
                            properties.getAnswerThinkingLevel());
                }
                response = http.send(httpRequest(request, false, timeout),
                        HttpResponse.BodyHandlers.ofInputStream());
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String body = new String(response.body().readNBytes(500), StandardCharsets.UTF_8);
                response.body().close();
                throw new TutorAiException("Gemini returned HTTP " + response.statusCode() + ": " + body);
            }
            return response;
        } catch (IOException e) {
            throw new TutorAiException("Gemini request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Gemini request interrupted", e);
        }
    }

    private HttpRequest httpRequest(Request request, boolean withThinking, Duration timeout)
            throws IOException {
        String url = properties.getApiBaseUrl() + "/models/" + properties.getModel() + ":streamGenerateContent?alt=sse";
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("x-goog-api-key", properties.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body(request, withThinking))))
                .build();
    }

    private Map<String, Object> body(Request request, boolean withThinking) {
        List<Map<String, Object>> contents = new ArrayList<>();
        for (Turn turn : request.contents()) {
            contents.add(Map.of(
                    "role", turn.fromModel() ? "model" : "user",
                    "parts", List.of(Map.of("text", turn.text()))));
        }
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("responseMimeType", "text/plain");
        if (withThinking) {
            config.put("thinkingConfig", Map.of("thinkingLevel", properties.getAnswerThinkingLevel()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))));
        body.put("contents", contents);
        body.put("generationConfig", config);
        return body;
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
