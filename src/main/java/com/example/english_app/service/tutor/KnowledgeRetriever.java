package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.ChunkScope;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.port.CourseAccessPort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Hybrid search (meaning + keywords, merged by reciprocal rank) limited to what the asker may read. */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeRetriever {

    static final int POOL = 20;
    static final int FREE_LIMIT = 5;
    static final int DOCUMENT_LIMIT = 6;
    static final int LIBRARY_WITH_DOCUMENT_LIMIT = 2;
    static final int RELATED_LIMIT = 2;
    static final int MAX_SOURCES = 9;
    private static final double LEVEL_BOOST = 0.005;
    private static final List<String> LEVELS = List.of("A1", "A2", "B1", "B2", "C1", "C2");

    private final KbChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final CourseAccessPort courseAccess;
    private final TutorMetrics metrics;

    /** Which parts of the search run; production runs all of them, the evaluation switches parts off to measure them. */
    public record RetrievalOptions(boolean vector, boolean keywords, boolean cefrBoost, boolean relations) {

        public static final RetrievalOptions ALL = new RetrievalOptions(true, true, true, true);
    }

    /**
     * @param documentId a course material the conversation is about, already checked as readable
     * @param conversationWithAttachments the conversation id when it has ready attachments, otherwise null
     */
    public List<RetrievedChunk> retrieve(TutorUser user, String learnerCefr, String question, Long documentId,
            Long conversationWithAttachments) {
        return retrieve(user, learnerCefr, question, documentId, conversationWithAttachments, RetrievalOptions.ALL);
    }

    public List<RetrievedChunk> retrieve(TutorUser user, String learnerCefr, String question, Long documentId,
            Long conversationWithAttachments, RetrievalOptions options) {
        float[] vector = options.vector() ? queryVector(question) : null;
        String keywords = options.keywords() ? TutorText.keywordQuery(question) : null;
        String boostCefr = options.cefrBoost() ? learnerCefr : null;
        Map<Long, RetrievedChunk> found = new LinkedHashMap<>();
        List<ChunkScope> narrow = new ArrayList<>();
        if (documentId != null) {
            narrow.add(ChunkScope.document(documentId));
        }
        if (conversationWithAttachments != null) {
            narrow.add(ChunkScope.attachments(conversationWithAttachments));
        }
        if (narrow.isEmpty()) {
            ChunkScope scope = ChunkScope.libraryAndMaterials(courseAccess.readableCourseIds(user.id(), user.role()));
            addBest(found, chunks.search(scope, vector, keywords, POOL), user, boostCefr, FREE_LIMIT);
        } else {
            int perScope = Math.max(1, DOCUMENT_LIMIT / narrow.size());
            for (ChunkScope scope : narrow) {
                addBest(found, chunks.search(scope, vector, keywords, POOL), user, boostCefr, perScope);
            }
            addBest(found, chunks.search(ChunkScope.library(), vector, keywords, POOL), user, boostCefr,
                    LIBRARY_WITH_DOCUMENT_LIMIT);
        }
        if (!options.relations()) {
            return new ArrayList<>(found.values());
        }
        Set<String> codes = new LinkedHashSet<>();
        found.values().stream().map(RetrievedChunk::grammarCode).filter(code -> code != null).forEach(codes::add);
        int room = Math.min(RELATED_LIMIT, MAX_SOURCES - found.size());
        for (RetrievedChunk related : chunks.relatedGrammar(codes, room + found.size())) {
            if (room <= 0) {
                break;
            }
            if (found.putIfAbsent(related.id(), related) == null) {
                room--;
            }
        }
        return new ArrayList<>(found.values());
    }

    /** {@code null} when embedding fails: the keyword search still finds sources, under the same access rules. */
    private float[] queryVector(String question) {
        try {
            return embeddings.embedQuery(question);
        } catch (RuntimeException e) {
            log.warn("Question embedding failed, searching by keywords only: {}", e.toString());
            metrics.keywordOnlySearch();
            return null;
        }
    }

    private static void addBest(Map<Long, RetrievedChunk> found, List<RetrievedChunk> candidates, TutorUser user,
            String learnerCefr, int limit) {
        candidates.stream()
                .map(chunk -> user.student() ? boosted(chunk, learnerCefr) : chunk)
                .sorted(Comparator.comparingDouble(RetrievedChunk::score).reversed())
                .filter(chunk -> !found.containsKey(chunk.id()))
                .limit(limit)
                .forEach(chunk -> found.put(chunk.id(), chunk));
    }

    /** Library content at the learner's level or one above is preferred, so explanations match what they can read. */
    static RetrievedChunk boosted(RetrievedChunk chunk, String learnerCefr) {
        if (!chunk.sourceType().isLibrary() || learnerCefr == null || chunk.cefr() == null) {
            return chunk;
        }
        int learner = LEVELS.indexOf(learnerCefr);
        int level = LEVELS.indexOf(chunk.cefr());
        if (learner < 0 || level < 0 || level > learner + 1) {
            return chunk;
        }
        return chunk.withScore(chunk.score() + LEVEL_BOOST);
    }
}
