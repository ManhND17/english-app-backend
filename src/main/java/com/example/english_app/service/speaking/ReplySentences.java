package com.example.english_app.service.speaking;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuts the partner's reply into sentences while it is still being streamed, so each sentence can be read aloud as
 * soon as it is complete. Fed the whole text so far on every update (the reply stream is cumulative); a sentence ends
 * at {@code . ! ?} (optionally followed by a closing quote or bracket) and whitespace, once it is at least
 * {@link #MIN_LENGTH} characters long, so "Mr. Brown" or "OK." on its own do not become a separate sentence.
 * Not thread-safe: one instance per reply.
 */
final class ReplySentences {

    static final int MIN_LENGTH = 12;

    private String latest = "";
    private int consumed;

    /** The sentences completed since the previous call, in order. */
    List<String> completed(String textSoFar) {
        latest = textSoFar == null ? "" : textSoFar;
        List<String> sentences = new ArrayList<>();
        int start = consumed;
        for (int i = consumed; i < latest.length() - 1; i++) {
            if (!isSentenceEnd(latest.charAt(i))) continue;
            int end = i + 1;
            while (end < latest.length() && isClosing(latest.charAt(end))) end++;
            if (end >= latest.length() || !Character.isWhitespace(latest.charAt(end))) continue;
            String sentence = latest.substring(start, end).strip();
            if (sentence.length() < MIN_LENGTH) continue;
            sentences.add(sentence);
            start = end;
            i = end - 1;
        }
        consumed = start;
        return sentences;
    }

    /**
     * What is left after the last completed sentence, once the reply is finished; blank when nothing is left.
     * {@code finished} is the final reply, used whole when nothing was streamed (a provider that answers in one go).
     */
    String rest(String finished) {
        if (latest.isEmpty() && consumed == 0) {
            return finished == null ? "" : finished.strip();
        }
        // The last streamed update can stop short of the final reply; read the tail of the final reply when it
        // continues what was already read.
        String read = latest.substring(0, Math.min(consumed, latest.length()));
        if (finished != null && finished.startsWith(read)) {
            return finished.substring(read.length()).strip();
        }
        return latest.substring(Math.min(consumed, latest.length())).strip();
    }

    private static boolean isSentenceEnd(char c) {
        return c == '.' || c == '!' || c == '?' || c == '…';
    }

    private static boolean isClosing(char c) {
        return c == '"' || c == '\'' || c == ')' || c == ']' || c == '”' || c == '’';
    }
}
