package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Keeps only citations and actions that point at sources the model was given, which the user may open. */
@Component
@RequiredArgsConstructor
public class TutorAnswerVerifier {

    static final int MAX_ACTIONS = 3;
    private static final String ACTION_START = "<action";
    private static final Pattern ACTION = Pattern.compile(
            "<action\\s+type=\"([A-Z_]+)\"\\s+id=\"(\\d+)\"(?:\\s+page=\"(\\d+)\")?\\s*>(.*?)</action>",
            Pattern.DOTALL);
    // [1], [2, 3] or [2][3]: each bracket holds one or more source numbers.
    private static final Pattern CITATION = Pattern.compile("\\[(\\d{1,2}(?:\\s*,\\s*\\d{1,2})*)]");
    // A citation with the spaces before it, so dropping one does not leave "V3 ." behind.
    private static final Pattern SPACED_CITATION = Pattern.compile("[ \\t]*\\[(\\d{1,2}(?:\\s*,\\s*\\d{1,2})*)]");

    private final ObjectMapper objectMapper;

    public record VerifiedAnswer(String content, ArrayNode citations, ArrayNode actions) {
    }

    public VerifiedAnswer verify(String raw, List<RetrievedChunk> sources, LearnerSnapshot snapshot) {
        return verify(raw, sources, snapshot, null);
    }

    /** @param contextExerciseId the exercise of the result-screen item asked about, which may be opened too */
    public VerifiedAnswer verify(String raw, List<RetrievedChunk> sources, LearnerSnapshot snapshot,
            Long contextExerciseId) {
        return new VerifiedAnswer(withValidCitations(visible(raw), sources.size()), citations(raw, sources),
                actions(raw, sources, snapshot, contextExerciseId));
    }

    /**
     * The answer without action tags. While streaming, a tag that has only started ("&lt;act") is held back too, so
     * the user never sees markup.
     */
    public static String visible(String raw) {
        int tag = raw.indexOf(ACTION_START);
        String text = tag >= 0 ? raw.substring(0, tag) : raw;
        int partial = text.lastIndexOf('<');
        if (partial >= 0 && ACTION_START.startsWith(text.substring(partial))) {
            text = text.substring(0, partial);
        }
        return tag >= 0 ? text.stripTrailing() : text;
    }

    /** Drops citation numbers with no source behind them: the app could not open them. */
    static String withValidCitations(String text, int sourceCount) {
        Matcher matcher = SPACED_CITATION.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            List<String> valid = Arrays.stream(matcher.group(1).split(","))
                    .map(String::strip)
                    .filter(number -> Integer.parseInt(number) >= 1 && Integer.parseInt(number) <= sourceCount)
                    .toList();
            String spaces = matcher.group().substring(0, matcher.group().indexOf('['));
            String replacement = valid.isEmpty() ? "" : spaces + "[" + String.join(", ", valid) + "]";
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    ArrayNode citations(String raw, List<RetrievedChunk> sources) {
        Set<Integer> cited = new TreeSet<>();
        Matcher matcher = CITATION.matcher(visible(raw));
        while (matcher.find()) {
            for (String number : matcher.group(1).split(",")) {
                int n = Integer.parseInt(number.strip());
                if (n >= 1 && n <= sources.size()) {
                    cited.add(n);
                }
            }
        }
        ArrayNode citations = objectMapper.createArrayNode();
        for (int n : cited) {
            RetrievedChunk chunk = sources.get(n - 1);
            ObjectNode citation = citations.addObject();
            citation.put("n", n);
            citation.put("sourceType", chunk.sourceType().name());
            citation.put("sourceId", chunk.refId());
            if (chunk.courseId() != null) {
                citation.put("courseId", chunk.courseId());
            }
            citation.put("title", chunk.title());
            if (chunk.pageFrom() != null) {
                citation.put("page", chunk.pageFrom());
                citation.put("unit", chunk.unit().name());
            }
        }
        return citations;
    }

    ArrayNode actions(String raw, List<RetrievedChunk> sources, LearnerSnapshot snapshot, Long contextExerciseId) {
        ArrayNode actions = objectMapper.createArrayNode();
        Set<String> seen = new HashSet<>();
        Matcher matcher = ACTION.matcher(raw);
        while (matcher.find() && actions.size() < MAX_ACTIONS) {
            String type = matcher.group(1);
            long id = Long.parseLong(matcher.group(2));
            Integer page = matcher.group(3) == null ? null : Integer.valueOf(matcher.group(3));
            String label = TutorText.shorten(matcher.group(4), 80);
            boolean contextExercise = "OPEN_EXERCISE".equals(type) && contextExerciseId != null
                    && contextExerciseId == id;
            if (label.isEmpty() || !seen.add(type + ":" + id)
                    || !(contextExercise || opens(type, id, sources, snapshot))) {
                continue;
            }
            ObjectNode action = actions.addObject();
            action.put("type", type);
            action.put("id", id);
            action.put("label", label);
            if ("OPEN_MATERIAL".equals(type)) {
                List<RetrievedChunk> given = sources.stream()
                        .filter(chunk -> chunk.sourceType() == KbSourceType.MATERIAL && chunk.refId() == id)
                        .toList();
                action.put("courseId", given.getFirst().courseId());
                if (page != null && withinGivenPages(given, page)) {
                    action.put("page", page);
                    action.put("unit", given.getFirst().unit().name());
                }
            }
        }
        return actions;
    }

    /**
     * Only ids the model was shown. An id that merely exists is not enough: the model sometimes takes a citation number
     * [3] for an id, and a real grammar point 3 would then open the wrong page.
     */
    private static boolean opens(String type, long id, List<RetrievedChunk> sources, LearnerSnapshot snapshot) {
        return switch (type) {
            case "OPEN_MATERIAL" -> given(sources, KbSourceType.MATERIAL, id);
            case "OPEN_EXERCISE" -> given(sources, KbSourceType.EXERCISE_ITEM, id)
                    || (snapshot != null && snapshot.recentMistakes().stream().anyMatch(m -> m.exerciseId() == id));
            case "OPEN_GRAMMAR" -> given(sources, KbSourceType.GRAMMAR_POINT, id);
            case "OPEN_VOCABULARY" -> given(sources, KbSourceType.VOCABULARY, id)
                    || (snapshot != null && snapshot.hardestWords().stream().anyMatch(w -> w.vocabularyId() == id));
            default -> false;
        };
    }

    /** A page the model did not see could be made up, so the material opens at its start instead. */
    private static boolean withinGivenPages(List<RetrievedChunk> given, int page) {
        return given.stream().anyMatch(chunk -> chunk.pageFrom() != null
                && page >= chunk.pageFrom() && page <= (chunk.pageTo() == null ? chunk.pageFrom() : chunk.pageTo()));
    }

    private static boolean given(List<RetrievedChunk> sources, KbSourceType type, long id) {
        return sources.stream().anyMatch(chunk -> chunk.sourceType() == type && chunk.refId() == id);
    }
}
