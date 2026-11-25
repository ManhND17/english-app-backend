package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Keeps only citations to sources the model was given and actions that open something real the user may open. */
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

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public record VerifiedAnswer(String content, ArrayNode citations, ArrayNode actions) {
    }

    public VerifiedAnswer verify(String raw, List<RetrievedChunk> sources, LearnerSnapshot snapshot) {
        return new VerifiedAnswer(visible(raw), citations(raw, sources), actions(raw, sources, snapshot));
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
            }
        }
        return citations;
    }

    ArrayNode actions(String raw, List<RetrievedChunk> sources, LearnerSnapshot snapshot) {
        ArrayNode actions = objectMapper.createArrayNode();
        Set<String> seen = new HashSet<>();
        Matcher matcher = ACTION.matcher(raw);
        while (matcher.find() && actions.size() < MAX_ACTIONS) {
            String type = matcher.group(1);
            long id = Long.parseLong(matcher.group(2));
            Integer page = matcher.group(3) == null ? null : Integer.valueOf(matcher.group(3));
            String label = TutorText.shorten(matcher.group(4), 80);
            if (label.isEmpty() || !seen.add(type + ":" + id) || !opens(type, id, sources, snapshot)) {
                continue;
            }
            ObjectNode action = actions.addObject();
            action.put("type", type);
            action.put("id", id);
            action.put("label", label);
            if ("OPEN_MATERIAL".equals(type)) {
                sources.stream()
                        .filter(chunk -> chunk.sourceType() == KbSourceType.MATERIAL && chunk.refId() == id)
                        .findFirst()
                        .ifPresent(chunk -> action.put("courseId", chunk.courseId()));
                if (page != null) {
                    action.put("page", page);
                }
            }
        }
        return actions;
    }

    private boolean opens(String type, long id, List<RetrievedChunk> sources, LearnerSnapshot snapshot) {
        return switch (type) {
            // Materials are limited to the ones retrieved, which were already filtered by course access.
            case "OPEN_MATERIAL" -> given(sources, KbSourceType.MATERIAL, id);
            case "OPEN_EXERCISE" -> given(sources, KbSourceType.EXERCISE_ITEM, id)
                    || (snapshot != null && snapshot.recentMistakes().stream().anyMatch(m -> m.exerciseId() == id))
                    || exists("""
                            SELECT count(*) FROM skill_exercises
                            WHERE id = ? AND status = 'PUBLISHED' AND content_scope = 'SYSTEM'
                            """, id);
            case "OPEN_GRAMMAR" -> given(sources, KbSourceType.GRAMMAR_POINT, id)
                    || exists("SELECT count(*) FROM grammar_points WHERE id = ? AND is_active "
                            + "AND content_scope = 'SYSTEM'", id);
            case "OPEN_VOCABULARY" -> given(sources, KbSourceType.VOCABULARY, id)
                    || exists("SELECT count(*) FROM vocabulary WHERE id = ? AND status = 'PUBLISHED'", id);
            default -> false;
        };
    }

    private static boolean given(List<RetrievedChunk> sources, KbSourceType type, long id) {
        return sources.stream().anyMatch(chunk -> chunk.sourceType() == type && chunk.refId() == id);
    }

    private boolean exists(String sql, long id) {
        Integer count = jdbc.queryForObject(sql, Integer.class, id);
        return count != null && count > 0;
    }
}
