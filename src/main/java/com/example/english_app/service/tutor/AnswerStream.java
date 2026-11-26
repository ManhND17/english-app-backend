package com.example.english_app.service.tutor;

import java.time.Duration;
import java.util.function.LongPredicate;

/**
 * Collects the text of one answer as Gemini streams it: sends batched deltas, saves progress for clients that
 * reopen the conversation, and stops when the user cancels. Used by a single thread.
 */
final class AnswerStream {

    private static final long CANCEL_CHECK_NANOS = Duration.ofMillis(300).toNanos();

    private final TutorEvents.Target target;
    private final long messageId;
    private final TutorEvents events;
    private final TutorMessageWriter writer;
    private final LongPredicate cancelRequested;
    private final long flushNanos;
    private final int flushChars;
    private final long saveNanos;
    private final long startedNanos;

    private final StringBuilder raw = new StringBuilder();
    private int sentLength;
    private int seq;
    private long lastFlush;
    private long lastSave;
    private long lastCancelCheck;
    private Long firstTextNanos;

    AnswerStream(TutorEvents.Target target, long startedNanos, TutorEvents events, TutorMessageWriter writer,
            LongPredicate cancelRequested, Duration flushInterval, int flushChars, Duration saveInterval) {
        this.target = target;
        this.messageId = target.messageId();
        this.startedNanos = startedNanos;
        this.events = events;
        this.writer = writer;
        this.cancelRequested = cancelRequested;
        this.flushNanos = flushInterval.toNanos();
        this.flushChars = flushChars;
        this.saveNanos = saveInterval.toNanos();
        long now = System.nanoTime();
        this.lastFlush = now;
        this.lastSave = now;
        this.lastCancelCheck = now;
    }

    /** @return false to stop generating: the user asked to cancel */
    boolean accept(String piece) {
        long now = System.nanoTime();
        if (firstTextNanos == null) {
            firstTextNanos = now;
        }
        raw.append(piece);
        String visible = visible();
        if (now - lastFlush >= flushNanos || visible.length() - sentLength >= flushChars) {
            flush(visible);
            lastFlush = now;
        }
        if (now - lastSave >= saveNanos) {
            writer.saveProgress(messageId, visible);
            lastSave = now;
        }
        if (now - lastCancelCheck >= CANCEL_CHECK_NANOS) {
            lastCancelCheck = now;
            return !cancelRequested.test(messageId);
        }
        return true;
    }

    void flush() {
        flush(visible());
    }

    String rawText() {
        return raw.toString();
    }

    String visible() {
        return TutorAnswerVerifier.visible(raw.toString());
    }

    Integer latencyMillis() {
        return firstTextNanos == null ? null : (int) ((firstTextNanos - startedNanos) / 1_000_000);
    }

    private void flush(String visible) {
        if (visible.length() > sentLength) {
            events.delta(target, ++seq, visible.substring(sentLength));
            sentLength = visible.length();
        }
    }
}
