package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.KbChunk;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.KbSourceType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Embeds the shared learning content (grammar points, explained exercise items, published words) into kb_chunk.
 * Unchanged chunks keep their embedding, so an hourly run only pays for what was edited.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeIndexer {

    private static final int READ_BATCH = 200;

    private final JdbcTemplate jdbc;
    private final KbChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final AtomicBoolean running = new AtomicBoolean();

    public record Result(int embedded, int removed) {
    }

    /** Returns null when a run is already in progress on this instance. */
    public Result reindex() {
        if (!running.compareAndSet(false, true)) {
            return null;
        }
        try {
            int embedded = 0;
            int removed = 0;
            for (KbSourceType type : List.of(KbSourceType.GRAMMAR_POINT, KbSourceType.EXERCISE_ITEM,
                    KbSourceType.VOCABULARY)) {
                Result result = index(type, read(type));
                embedded += result.embedded();
                removed += result.removed();
            }
            log.info("Tutor knowledge base indexed: embedded={}, removed={}", embedded, removed);
            return new Result(embedded, removed);
        } finally {
            running.set(false);
        }
    }

    private Result index(KbSourceType type, List<KbChunk> current) {
        Map<String, String> stored = chunks.hashesOf(type);
        List<KbChunk> changed = current.stream()
                .filter(chunk -> !chunk.contentHash().equals(stored.get(KbChunkStore.key(chunk.sourceId(), 0))))
                .toList();
        int embedded = 0;
        for (int from = 0; from < changed.size(); from += READ_BATCH) {
            List<KbChunk> batch = changed.subList(from, Math.min(changed.size(), from + READ_BATCH));
            List<float[]> vectors = embeddings.embedDocuments(batch.stream().map(KbChunk::content).toList());
            List<KbChunk> embeddedBatch = new ArrayList<>(batch.size());
            for (int i = 0; i < batch.size(); i++) {
                embeddedBatch.add(batch.get(i).withEmbedding(vectors.get(i)));
            }
            chunks.upsert(embeddedBatch);
            embedded += batch.size();
        }
        Set<Long> keep = new HashSet<>();
        current.forEach(chunk -> keep.add(chunk.sourceId()));
        return new Result(embedded, chunks.deleteMissing(type, keep));
    }

    private List<KbChunk> read(KbSourceType type) {
        return switch (type) {
            case GRAMMAR_POINT -> jdbc.query("""
                    SELECT id, code, name_vi, name_en, cefr_level, summary_vi FROM grammar_points
                    WHERE is_active AND content_scope = 'SYSTEM'
                    """, (row, n) -> chunk(type, row.getLong("id"), row.getLong("id"),
                    row.getString("name_en") + " – " + row.getString("name_vi"), row.getString("cefr_level"),
                    row.getString("code"), grammarContent(row.getString("name_en"), row.getString("name_vi"),
                            row.getString("cefr_level"), row.getString("summary_vi"))));
            case EXERCISE_ITEM -> jdbc.query("""
                    SELECT i.id, i.exercise_id, i.prompt::text AS prompt, i.options::text AS options,
                           i.expected_answer, i.explanation_vi, e.title, e.cefr_level, gp.code AS grammar_code,
                           gp.name_en AS grammar_name
                    FROM skill_exercise_items i
                    JOIN skill_exercises e ON e.id = i.exercise_id
                    LEFT JOIN grammar_points gp ON gp.id = e.grammar_point_id
                    WHERE e.status = 'PUBLISHED' AND e.content_scope = 'SYSTEM'
                      AND i.explanation_vi IS NOT NULL AND btrim(i.explanation_vi) <> ''
                    """, (row, n) -> chunk(type, row.getLong("id"), row.getLong("exercise_id"),
                    row.getString("title"), row.getString("cefr_level"), row.getString("grammar_code"),
                    exerciseContent(row.getLong("exercise_id"), row.getString("title"), row.getString("prompt"),
                            row.getString("options"), row.getString("expected_answer"),
                            row.getString("explanation_vi"), row.getString("grammar_name"))));
            case VOCABULARY -> jdbc.query("""
                    SELECT id, word, ipa_transcription, cefr_level, definition_vi, example_sentences_json,
                           collocation_json, nuance_note
                    FROM vocabulary WHERE status = 'PUBLISHED'
                    """, (row, n) -> chunk(type, row.getLong("id"), row.getLong("id"), row.getString("word"),
                    row.getString("cefr_level"), null, vocabularyContent(row.getString("word"),
                            row.getString("ipa_transcription"), row.getString("cefr_level"),
                            row.getString("definition_vi"), row.getString("example_sentences_json"),
                            row.getString("collocation_json"), row.getString("nuance_note"))));
            default -> throw new IllegalArgumentException("Not a library source: " + type);
        };
    }

    static String grammarContent(String nameEn, String nameVi, String cefr, String summaryVi) {
        return "Điểm ngữ pháp: " + nameEn + " (" + nameVi + ")\nTrình độ: " + cefr + "\n" + summaryVi;
    }

    static String exerciseContent(long exerciseId, String title, String promptJson, String optionsJson,
            String expectedAnswer, String explanationVi, String grammarName) {
        StringBuilder text = new StringBuilder("Bài luyện #").append(exerciseId).append(": ").append(title).append('\n');
        text.append("Câu hỏi: ").append(String.join(" / ", TutorText.strings(promptJson))).append('\n');
        List<String> options = TutorText.strings(optionsJson);
        if (!options.isEmpty()) {
            text.append("Lựa chọn: ").append(String.join(" · ", options)).append('\n');
        }
        text.append("Đáp án đúng: ").append(expectedAnswer).append('\n');
        text.append("Giải thích: ").append(explanationVi);
        if (grammarName != null) {
            text.append("\nĐiểm ngữ pháp: ").append(grammarName);
        }
        return text.toString();
    }

    static String vocabularyContent(String word, String ipa, String cefr, String definitionVi, String examplesJson,
            String collocationsJson, String nuance) {
        StringJoiner text = new StringJoiner("\n");
        text.add("Từ vựng: " + word + (TutorText.blank(ipa) ? "" : " /" + ipa.replace("/", "") + "/")
                + (TutorText.blank(cefr) ? "" : " (" + cefr + ")"));
        text.add("Nghĩa: " + definitionVi);
        List<String> examples = TutorText.strings(examplesJson);
        if (!examples.isEmpty()) {
            text.add("Ví dụ: " + String.join(" — ", examples));
        }
        List<String> collocations = TutorText.strings(collocationsJson);
        if (!collocations.isEmpty()) {
            text.add("Cụm từ: " + String.join(" — ", collocations));
        }
        if (!TutorText.blank(nuance)) {
            text.add("Sắc thái: " + nuance);
        }
        return text.toString();
    }

    private static KbChunk chunk(KbSourceType type, long sourceId, long refId, String title, String cefr,
            String grammarCode, String content) {
        return new KbChunk(type, sourceId, 0, refId, null, null, null, TutorText.shorten(title, 300), null, null,
                cefr, grammarCode, content, TutorText.sha256(content), null);
    }
}
