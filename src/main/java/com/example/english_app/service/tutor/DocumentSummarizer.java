package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorPageUnit;
import com.example.english_app.entity.tutor.TutorDocument;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import com.example.english_app.service.tutor.TutorLlmClient.Result;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Summary of a whole document (design §4.6). A summary is stored and reused while the file is unchanged; long
 * documents are summarized 20 pages at a time and the part summaries merged (only the merge is streamed).
 */
@Service
@RequiredArgsConstructor
public class DocumentSummarizer {

    static final int PAGES_PER_PART = 20;
    private static final int PARALLEL_PARTS = 3;
    private static final Duration LOCK_TTL = Duration.ofSeconds(130);
    private static final Pattern PAGE_MARK = Pattern.compile("\\[\\[page (\\d+)]]");

    private final TutorDocumentRepository documents;
    private final TutorLlmClient llm;
    private final TutorPromptBuilder prompts;
    private final StringRedisTemplate redis;
    private final TutorProperties properties;
    private final TransactionTemplate transactions;

    public record Outcome(String text, Integer inputTokens, Integer outputTokens, boolean stopped, boolean reused) {
    }

    Outcome summarize(TutorUser user, long documentId, AnswerStream stream, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        TutorDocument document = load(documentId);
        if (fresh(document)) {
            return new Outcome(document.getSummary(), 0, 0, false, true);
        }
        String lockKey = "tutor:summary:" + documentId;
        String token = UUID.randomUUID().toString();
        while (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(lockKey, token, LOCK_TTL))) {
            // Someone else is summarizing this document: wait for their summary instead of paying twice.
            if (System.nanoTime() > deadline) {
                throw new TutorAiException("Timed out waiting for another summary of document " + documentId);
            }
            sleep();
            document = load(documentId);
            if (fresh(document)) {
                return new Outcome(document.getSummary(), 0, 0, false, true);
            }
        }
        try {
            document = load(documentId);
            if (fresh(document)) {
                return new Outcome(document.getSummary(), 0, 0, false, true);
            }
            return write(user, document, stream, deadline);
        } finally {
            if (token.equals(redis.opsForValue().get(lockKey))) {
                redis.delete(lockKey);
            }
        }
    }

    private Outcome write(TutorUser user, TutorDocument document, AnswerStream stream, long deadline) {
        String text = document.getExtractedText();
        if (text == null || text.isBlank()) {
            throw ErrorCode.TUTOR_DOCUMENT_NO_TEXT.toException();
        }
        TutorPageUnit unit = TutorPageUnit.of(document.getFileType());
        int inputTokens = 0;
        int outputTokens = 0;
        Result result;
        if (text.length() <= properties.getDocument().getSummaryDirectMaxChars()) {
            result = llm.stream(prompts.summary(user.role(), document.getTitle(), text, unit), remaining(deadline),
                    stream::accept);
        } else {
            List<Result> parts = summarizeParts(split(text, unit), deadline);
            List<String> partTexts = new ArrayList<>();
            for (Result part : parts) {
                partTexts.add(part.text());
                inputTokens += tokens(part.inputTokens());
                outputTokens += tokens(part.outputTokens());
            }
            result = llm.stream(prompts.summaryFromParts(user.role(), document.getTitle(), partTexts, unit),
                    remaining(deadline), stream::accept);
        }
        inputTokens += tokens(result.inputTokens());
        outputTokens += tokens(result.outputTokens());
        String summary = TutorAnswerVerifier.visible(result.text()).strip();
        if (!result.stopped() && document.getFileHash() != null) {
            transactions.executeWithoutResult(status ->
                    documents.saveSummary(document.getId(), summary, document.getFileHash()));
        }
        return new Outcome(summary, inputTokens, outputTokens, result.stopped(), false);
    }

    private List<Result> summarizeParts(List<String[]> parts, long deadline) {
        Semaphore parallel = new Semaphore(PARALLEL_PARTS);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Result>> futures = new ArrayList<>();
            for (String[] part : parts) {
                futures.add(executor.submit(() -> {
                    parallel.acquire();
                    try {
                        return llm.generate(prompts.summaryPart(part[0], part[1]), remaining(deadline));
                    } finally {
                        parallel.release();
                    }
                }));
            }
            List<Result> results = new ArrayList<>();
            for (Future<Result> future : futures) {
                results.add(future.get());
            }
            return results;
        } catch (ExecutionException e) {
            throw e.getCause() instanceof TutorAiException ai ? ai
                    : new TutorAiException("Summary of a document part failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Summary interrupted", e);
        }
    }

    /** Groups of {@link #PAGES_PER_PART} pages as {label, text}, cut at the [[page n]] markers. */
    static List<String[]> split(String marked, TutorPageUnit unit) {
        List<int[]> starts = new ArrayList<>();
        Matcher matcher = PAGE_MARK.matcher(marked);
        while (matcher.find()) {
            starts.add(new int[] {matcher.start(), Integer.parseInt(matcher.group(1))});
        }
        List<String[]> parts = new ArrayList<>();
        if (starts.isEmpty()) {
            parts.add(new String[] {"toàn bộ", marked});
            return parts;
        }
        for (int i = 0; i < starts.size(); i += PAGES_PER_PART) {
            int last = Math.min(starts.size(), i + PAGES_PER_PART) - 1;
            int end = last + 1 < starts.size() ? starts.get(last + 1)[0] : marked.length();
            String label = unit.word() + " " + starts.get(i)[1] + "–" + starts.get(last)[1];
            parts.add(new String[] {label, marked.substring(starts.get(i)[0], end)});
        }
        return parts;
    }

    private TutorDocument load(long documentId) {
        return documents.findById(documentId).orElseThrow(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND::toException);
    }

    private static boolean fresh(TutorDocument document) {
        return document.getSummary() != null && document.getFileHash() != null
                && document.getFileHash().equals(document.getSummaryFileHash());
    }

    private static Duration remaining(long deadline) {
        long nanos = deadline - System.nanoTime();
        if (nanos <= 0) {
            throw new TutorAiException("Summary timed out");
        }
        return Duration.ofNanos(nanos);
    }

    private static int tokens(Integer value) {
        return value == null ? 0 : value;
    }

    private static void sleep() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TutorAiException("Summary interrupted", e);
        }
    }
}
