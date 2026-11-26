package com.example.english_app.repository.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import java.sql.ResultSet;
import java.sql.SQLException;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * kb_chunk through JDBC: Hibernate validation does not know the pgvector type, so the table has no entity.
 * Every call runs in a transaction that puts the extensions schema on the search path, where Supabase keeps pgvector.
 */
@Repository
@RequiredArgsConstructor
public class KbChunkStore {

    private static final String LIBRARY_TYPES = "('GRAMMAR_POINT', 'EXERCISE_ITEM', 'VOCABULARY')";
    private static final int RRF_K = 60;

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final TutorProperties properties;

    private volatile Boolean iterativeScan;

    public Map<String, String> hashesOf(KbSourceType sourceType) {
        return inTransaction(() -> {
            Map<String, String> hashes = new HashMap<>();
            // Chunks of another embedding model are left out, so the indexer embeds them again.
            jdbc.query("""
                    SELECT source_id, chunk_index, content_hash FROM kb_chunk
                    WHERE source_type = :type AND embedding_model = :model
                    """,
                    Map.of("type", sourceType.name(), "model", properties.embeddingModelId()),
                    row -> {
                        hashes.put(key(row.getLong(1), row.getInt(2)), row.getString(3));
                    });
            return hashes;
        });
    }

    public static String key(long sourceId, int chunkIndex) {
        return sourceId + ":" + chunkIndex;
    }

    public void upsert(List<KbChunk> chunks) {
        if (chunks.isEmpty()) {
            return;
        }
        inTransaction(() -> {
            jdbc.batchUpdate("""
                    INSERT INTO kb_chunk (source_type, source_id, chunk_index, ref_id, document_id, course_id,
                                          conversation_id, title, page_from, page_to, cefr, grammar_code, content,
                                          content_hash, embedding, embedding_model, updated_at)
                    VALUES (:sourceType, :sourceId, :chunkIndex, :refId, :documentId, :courseId, :conversationId,
                            :title, :pageFrom, :pageTo, :cefr, :grammarCode, :content, :contentHash,
                            CAST(:embedding AS vector), :embeddingModel, :now)
                    ON CONFLICT (source_type, source_id, chunk_index) DO UPDATE SET
                        ref_id = EXCLUDED.ref_id, document_id = EXCLUDED.document_id, course_id = EXCLUDED.course_id,
                        conversation_id = EXCLUDED.conversation_id, title = EXCLUDED.title,
                        page_from = EXCLUDED.page_from, page_to = EXCLUDED.page_to, cefr = EXCLUDED.cefr,
                        grammar_code = EXCLUDED.grammar_code, content = EXCLUDED.content,
                        content_hash = EXCLUDED.content_hash, embedding = EXCLUDED.embedding,
                        embedding_model = EXCLUDED.embedding_model, updated_at = EXCLUDED.updated_at
                    """, chunks.stream().map(this::params).toArray(MapSqlParameterSource[]::new));
            return null;
        });
    }

    /** Deletes the chunks of {@code sourceType} whose source is no longer in {@code keep}. */
    public int deleteMissing(KbSourceType sourceType, Collection<Long> keep) {
        return inTransaction(() -> jdbc.update("""
                DELETE FROM kb_chunk WHERE source_type = :type AND NOT (source_id = ANY(:ids))
                """, new MapSqlParameterSource("type", sourceType.name())
                .addValue("ids", keep.toArray(Long[]::new))));
    }

    public void replaceDocument(long documentId, List<KbChunk> chunks) {
        inTransaction(() -> {
            jdbc.update("DELETE FROM kb_chunk WHERE document_id = :id", Map.of("id", documentId));
            upsert(chunks);
            return null;
        });
    }

    public void retitleDocument(long documentId, String title) {
        inTransaction(() -> jdbc.update("UPDATE kb_chunk SET title = :title WHERE document_id = :id AND title <> :title",
                Map.of("id", documentId, "title", title)));
    }

    /** Documents with chunks written by another embedding model. */
    public List<Long> documentsWithOtherModel() {
        return inTransaction(() -> jdbc.queryForList("""
                SELECT DISTINCT document_id FROM kb_chunk
                WHERE document_id IS NOT NULL AND embedding_model IS DISTINCT FROM :model
                """, Map.of("model", properties.embeddingModelId()), Long.class));
    }

    public boolean embeddedWithCurrentModel(long documentId) {
        Integer stale = inTransaction(() -> jdbc.queryForObject("""
                SELECT count(*) FROM kb_chunk
                WHERE document_id = :id AND embedding_model IS DISTINCT FROM :model
                """, Map.of("id", documentId, "model", properties.embeddingModelId()), Integer.class));
        return stale == null || stale == 0;
    }

    /**
     * @param queryVector the question's embedding; {@code null} when embedding failed, leaving the keyword search
     */
    public List<RetrievedChunk> search(ChunkScope scope, float[] queryVector, String keywordQuery, int pool) {
        boolean semantic = queryVector != null;
        boolean keywords = keywordQuery != null && !keywordQuery.isBlank();
        if (!semantic && !keywords) {
            return List.of();
        }
        return inTransaction(() -> {
            MapSqlParameterSource params = new MapSqlParameterSource().addValue("pool", pool);
            String where = "(" + scopeCondition(scope, params) + ")";
            String semanticCte = "semantic AS (SELECT NULL::bigint AS id, NULL::bigint AS rank WHERE false)";
            if (semantic) {
                params.addValue("vector", vectorLiteral(queryVector)).addValue("model", properties.embeddingModelId());
                if (!scope.narrow() && supportsIterativeScan()) {
                    // HNSW filters after scanning; without this a selective scope could return fewer rows than asked.
                    jdbc.getJdbcTemplate().execute("SET LOCAL hnsw.iterative_scan = relaxed_order");
                }
                // "+ 0" keeps a narrow scope off the HNSW index: an exact scan of one document is cheap and complete.
                String distanceOrder = scope.narrow() ? "(embedding <=> CAST(:vector AS vector)) + 0"
                        : "embedding <=> CAST(:vector AS vector)";
                // Only vectors of the current model are comparable; keywords work whatever model wrote the chunk.
                semanticCte = """
                        semantic AS (
                            SELECT id, row_number() OVER (ORDER BY distance) AS rank FROM (
                                SELECT id, embedding <=> CAST(:vector AS vector) AS distance
                                FROM kb_chunk
                                WHERE %s AND embedding_model = :model
                                ORDER BY %s
                                LIMIT :pool) s)
                        """.formatted(where, distanceOrder);
            }
            String keywordCte = "keyword AS (SELECT NULL::bigint AS id, NULL::bigint AS rank WHERE false)";
            if (keywords) {
                params.addValue("keywords", keywordQuery);
                keywordCte = """
                        keyword AS (
                            SELECT id, row_number() OVER (ORDER BY score DESC) AS rank FROM (
                                SELECT id, ts_rank(tsv, query) AS score
                                FROM kb_chunk, to_tsquery('simple', tutor_unaccent(:keywords)) query
                                WHERE %s AND tsv @@ query
                                ORDER BY score DESC
                                LIMIT :pool) k)
                        """.formatted(where);
            }
            String sql = """
                    WITH %s,
                    %s
                    SELECT c.id, c.source_type, c.source_id, c.ref_id, c.document_id, c.course_id, c.title,
                           c.page_from, c.page_to, c.cefr, c.grammar_code, c.content, d.file_type,
                           COALESCE(1.0 / (%d + s.rank), 0) + COALESCE(1.0 / (%d + k.rank), 0) AS score
                    FROM kb_chunk c
                    LEFT JOIN kb_document d ON d.id = c.document_id
                    LEFT JOIN semantic s ON s.id = c.id
                    LEFT JOIN keyword k ON k.id = c.id
                    WHERE s.id IS NOT NULL OR k.id IS NOT NULL
                    ORDER BY score DESC, c.id
                    """.formatted(semanticCte, keywordCte, RRF_K, RRF_K);
            return jdbc.query(sql, params, KbChunkStore::retrieved);
        });
    }

    /**
     * Grammar points that are easy to confuse with, or must be learned before, the given codes, up to two steps away.
     * PREREQUISITE rows read "from before to", so they are walked backwards.
     */
    public List<RetrievedChunk> relatedGrammar(Collection<String> codes, int limit) {
        if (codes.isEmpty() || limit <= 0) {
            return List.of();
        }
        return inTransaction(() -> jdbc.query("""
                WITH RECURSIVE edges (a, b) AS (
                    SELECT from_code, to_code FROM kb_relation WHERE relation = 'CONTRAST'
                    UNION
                    SELECT to_code, from_code FROM kb_relation WHERE relation = 'PREREQUISITE'
                ), related (code, depth) AS (
                    SELECT b, 1 FROM edges WHERE a IN (:codes)
                    UNION ALL
                    SELECT e.b, r.depth + 1 FROM edges e JOIN related r ON e.a = r.code WHERE r.depth < 2
                ), nearest AS (
                    SELECT code, min(depth) AS depth FROM related WHERE code NOT IN (:codes) GROUP BY code
                )
                SELECT c.id, c.source_type, c.source_id, c.ref_id, c.document_id, c.course_id, c.title,
                       c.page_from, c.page_to, c.cefr, c.grammar_code, c.content, NULL AS file_type, 0 AS score
                FROM kb_chunk c JOIN nearest n ON n.code = c.grammar_code
                WHERE c.source_type = 'GRAMMAR_POINT'
                ORDER BY n.depth, c.id
                LIMIT :limit
                """, new MapSqlParameterSource("codes", codes).addValue("limit", limit), KbChunkStore::retrieved));
    }

    private boolean supportsIterativeScan() {
        Boolean supported = iterativeScan;
        if (supported == null) {
            String version = jdbc.getJdbcTemplate().queryForObject(
                    "SELECT extversion FROM pg_extension WHERE extname = 'vector'", String.class);
            supported = atLeast(version, 0, 8);
            iterativeScan = supported;
        }
        return supported;
    }

    static boolean atLeast(String version, int major, int minor) {
        if (version == null) {
            return false;
        }
        String[] parts = version.split("\\.");
        try {
            int actualMajor = Integer.parseInt(parts[0]);
            int actualMinor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return actualMajor > major || (actualMajor == major && actualMinor >= minor);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String scopeCondition(ChunkScope scope, MapSqlParameterSource params) {
        if (scope.documentId() != null) {
            params.addValue("documentId", scope.documentId());
            return "document_id = :documentId";
        }
        if (scope.conversationId() != null) {
            params.addValue("conversationId", scope.conversationId());
            return "source_type = 'ATTACHMENT' AND conversation_id = :conversationId";
        }
        List<String> parts = new ArrayList<>();
        if (scope.includeLibrary()) {
            parts.add("source_type IN " + LIBRARY_TYPES);
        }
        if (scope.includeMaterials()) {
            if (scope.courseIds() == null) {
                parts.add("source_type = 'MATERIAL'");
            } else if (!scope.courseIds().isEmpty()) {
                params.addValue("courseIds", scope.courseIds());
                parts.add("(source_type = 'MATERIAL' AND course_id IN (:courseIds))");
            }
        }
        return parts.isEmpty() ? "false" : String.join(" OR ", parts);
    }

    private <T> T inTransaction(Supplier<T> work) {
        return transactions.execute(status -> {
            jdbc.getJdbcTemplate().execute("SET LOCAL search_path = public, extensions");
            return work.get();
        });
    }

    private MapSqlParameterSource params(KbChunk chunk) {
        return new MapSqlParameterSource()
                .addValue("sourceType", chunk.sourceType().name())
                .addValue("sourceId", chunk.sourceId())
                .addValue("chunkIndex", chunk.chunkIndex())
                .addValue("refId", chunk.refId())
                .addValue("documentId", chunk.documentId())
                .addValue("courseId", chunk.courseId())
                .addValue("conversationId", chunk.conversationId())
                .addValue("title", chunk.title())
                .addValue("pageFrom", chunk.pageFrom())
                .addValue("pageTo", chunk.pageTo())
                .addValue("cefr", chunk.cefr())
                .addValue("grammarCode", chunk.grammarCode())
                .addValue("content", chunk.content())
                .addValue("contentHash", chunk.contentHash())
                .addValue("embedding", vectorLiteral(chunk.embedding()))
                .addValue("embeddingModel", properties.embeddingModelId())
                .addValue("now", AppTimeZone.now());
    }

    static String vectorLiteral(float[] vector) {
        StringBuilder text = new StringBuilder(vector.length * 10).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                text.append(',');
            }
            text.append(vector[i]);
        }
        return text.append(']').toString();
    }

    private static RetrievedChunk retrieved(ResultSet row, int rowNum) throws SQLException {
        return new RetrievedChunk(
                row.getLong("id"),
                KbSourceType.valueOf(row.getString("source_type")),
                row.getLong("source_id"),
                row.getLong("ref_id"),
                (Long) row.getObject("document_id"),
                (Long) row.getObject("course_id"),
                row.getString("title"),
                (Integer) row.getObject("page_from"),
                (Integer) row.getObject("page_to"),
                row.getString("cefr"),
                row.getString("grammar_code"),
                row.getString("content"),
                row.getString("file_type") == null ? null : TutorFileType.valueOf(row.getString("file_type")),
                row.getDouble("score"));
    }
}
