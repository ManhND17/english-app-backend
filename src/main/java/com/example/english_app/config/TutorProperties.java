package com.example.english_app.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.Locale;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** AI tutor chatbox (docs/ai_tutor/ai_tutor_design.md §6). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "tutor")
public class TutorProperties {

    /** Off: /tutor/** answers 503 and no tutor job or document processing runs. */
    private boolean enabled = false;

    /** Who writes the answers. */
    private Provider answerProvider = Provider.OPENAI;

    /** Who embeds chunks and questions; changing it re-embeds the whole knowledge base. */
    private Provider embeddingProvider = Provider.OPENAI;

    /** Must match the kb_chunk.embedding column. */
    @Min(1)
    private int embeddingDimensions = 768;

    /** Texts per embedding call; a large batch can exceed a per-minute token quota on its own and never pass. */
    @Min(1)
    @Max(100)
    private int embeddingBatchSize = 20;

    @Valid
    private OpenAi openai = new OpenAi();

    @Valid
    private Gemini gemini = new Gemini();

    @Min(1)
    @Max(4000)
    private int maxMessageChars = 1000;

    /** Per server instance. */
    @Min(1)
    private int maxConcurrentAnswers = 32;

    private Duration answerTimeout = Duration.ofSeconds(60);
    private Duration summaryTimeout = Duration.ofSeconds(120);

    /** Part of the answer's time budget; past it the answer searches by keywords only. */
    private Duration queryEmbeddingTimeout = Duration.ofSeconds(5);

    /** Output tokens of one answer; a summary gets its own, larger budget. */
    @Min(100)
    private int maxAnswerTokens = 1200;
    @Min(100)
    private int maxSummaryTokens = 4000;

    /** Searches a short follow-up ("ví dụ khác?") together with the question before it. */
    private boolean queryRewrite = true;

    /** Questions per user per minute, on top of one answer at a time; 0 turns it off. */
    @Min(0)
    private int perMinuteLimit = 10;

    /** Turns (question + answer) of history sent with a question. */
    @Min(0)
    private int historyTurns = 6;

    private Duration deltaFlushInterval = Duration.ofMillis(150);

    @Min(1)
    private int deltaFlushChars = 200;

    private Duration contentSaveInterval = Duration.ofSeconds(2);

    private Duration learnerSnapshotTtl = Duration.ofMinutes(5);

    /**
     * Questions per day for every user, an operational cap on top of the student's plan limit
     * (subscription_plans.tutor_daily_limit); empty = no cap.
     */
    private Integer dailyLimit;

    @NotBlank
    private String reindexCron = "0 0 * * * *";

    @Valid
    private Worker worker = new Worker();

    @Valid
    private Document document = new Document();

    @Valid
    private Attachment attachment = new Attachment();

    public enum Provider {
        OPENAI,
        GEMINI
    }

    /** OpenAI-compatible API: Azure OpenAI deployments (the model names are deployment names) or OpenAI itself. */
    @Getter
    @Setter
    public static class OpenAi {
        @NotBlank
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        @NotBlank
        private String model = "gpt-4.1-mini";
        @NotBlank
        private String embeddingModel = "text-embedding-3-small";
    }

    @Getter
    @Setter
    public static class Gemini {
        @NotBlank
        private String apiBaseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private String apiKey = "";
        @NotBlank
        private String model = "gemini-3.5-flash";
        /** Thinking level of answers; blank = model default. */
        private String answerThinkingLevel = "minimal";
        @NotBlank
        private String embeddingModel = "gemini-embedding-001";
    }

    /** Written next to every vector: vectors of different models or sizes cannot be compared. */
    public String embeddingModelId() {
        String model = embeddingProvider == Provider.OPENAI ? openai.getEmbeddingModel() : gemini.getEmbeddingModel();
        return embeddingProvider.name().toLowerCase(Locale.ROOT) + ":" + model + ":" + embeddingDimensions;
    }

    public String answerModel() {
        return answerProvider == Provider.OPENAI ? openai.getModel() : gemini.getModel();
    }

    @Getter
    @Setter
    public static class Worker {
        /** Off on an instance that should only answer questions. */
        private boolean enabled = true;
    }

    @Getter
    @Setter
    public static class Document {
        @Min(1)
        private int maxPages = 300;
        @Min(1000)
        private int maxChars = 400_000;
        @Min(1000)
        private int summaryDirectMaxChars = 300_000;
        @Min(500)
        private int chunkChars = 2800;
        @Min(0)
        private int chunkOverlapChars = 400;
        @Min(1)
        private int concurrentProcessing = 2;
        @Min(1)
        private int maxAttempts = 3;
        /** Fewer letters than this on the whole document means a scan without text. */
        @Min(0)
        private int minTextChars = 200;
        /** Reading the text of one file; a file that takes longer is marked FAILED. */
        private Duration extractionTimeout = Duration.ofSeconds(60);
    }

    @Getter
    @Setter
    public static class Attachment {
        @Min(1)
        private long maxBytes = 10L * 1024 * 1024;
        @Min(1)
        private int maxPerConversation = 3;
        private Duration ttl = Duration.ofDays(7);
        /** Uploaded bytes held in memory until read, per instance; uploads past it get 503 TUTOR_OVERLOADED. */
        @Min(1)
        private long maxPendingBytes = 100L * 1024 * 1024;
    }
}
