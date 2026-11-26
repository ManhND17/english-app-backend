package com.example.english_app.integration;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.repository.tutor.ChunkScope;
import com.example.english_app.repository.tutor.KbChunk;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The tutor's search against PostgreSQL with pgvector: the scope condition must keep every chunk the asker may not
 * read out of the results, whatever the ranking (spec §10.6).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
@Import({KbChunkStore.class, TutorProperties.class})
class KbChunkStorePostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    private static final int DIMENSIONS = 768;
    private static final long COURSE_A = 900_001L;
    private static final long COURSE_B = 900_002L;
    private static final long CONVERSATION_X = 800_001L;
    private static final long CONVERSATION_Y = 800_002L;

    @Autowired private KbChunkStore store;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM kb_chunk");
        store.upsert(List.of(
                library(KbSourceType.GRAMMAR_POINT, 1, "PRESENT_PERFECT", "Present perfect: have/has + V3", 0),
                library(KbSourceType.GRAMMAR_POINT, 2, "PAST_SIMPLE", "Past simple: V2 for finished time", 1),
                library(KbSourceType.VOCABULARY, 3, null, "Từ vựng: routine — thói quen hằng ngày", 2),
                material(10, COURSE_A, "Unit 3 course A: present perfect with since and for", 0),
                material(11, COURSE_B, "Unit 3 course B: present perfect secrets of another course", 0),
                attachment(20, CONVERSATION_X, "My notes: present perfect examples", 0),
                attachment(21, CONVERSATION_Y, "Someone else's file: present perfect", 0)));
    }

    @Test
    void aStudentSearchNeverReturnsMaterialsOfOtherCourses() {
        List<RetrievedChunk> found = store.search(ChunkScope.libraryAndMaterials(Set.of(COURSE_A)), axis(0),
                "present | perfect", 20);

        assertThat(found).extracting(RetrievedChunk::sourceType).doesNotContain(KbSourceType.ATTACHMENT);
        assertThat(found).filteredOn(chunk -> chunk.sourceType() == KbSourceType.MATERIAL)
                .extracting(RetrievedChunk::courseId).containsOnly(COURSE_A);
    }

    @Test
    void withoutCoursesOnlyTheSharedLibraryIsSearched() {
        List<RetrievedChunk> found = store.search(ChunkScope.libraryAndMaterials(Set.of()), axis(0),
                "present | perfect", 20);

        assertThat(found).isNotEmpty().allMatch(chunk -> chunk.sourceType().isLibrary());
    }

    @Test
    void administratorsSeeEveryCourse() {
        List<RetrievedChunk> found = store.search(ChunkScope.libraryAndMaterials(null), axis(0), "present", 20);

        assertThat(found).filteredOn(chunk -> chunk.sourceType() == KbSourceType.MATERIAL)
                .extracting(RetrievedChunk::courseId).containsExactlyInAnyOrder(COURSE_A, COURSE_B);
    }

    @Test
    void attachmentsAreFoundOnlyInTheirOwnConversation() {
        List<RetrievedChunk> found = store.search(ChunkScope.attachments(CONVERSATION_X), axis(0), "present", 20);

        assertThat(found).extracting(RetrievedChunk::sourceId).containsExactly(20L);
    }

    @Test
    void keywordsMatchWithoutVietnameseAccents() {
        List<RetrievedChunk> found = store.search(ChunkScope.library(), axis(50), "thoi | quen", 20);

        assertThat(found.getFirst().sourceId()).isEqualTo(3L);
    }

    @Test
    void confusablePointsAreAddedFromTheRelations() {
        List<RetrievedChunk> related = store.relatedGrammar(List.of("PRESENT_PERFECT"), 5);

        assertThat(related).extracting(RetrievedChunk::grammarCode).contains("PAST_SIMPLE")
                .doesNotContain("PRESENT_PERFECT");
    }

    @Test
    void reindexingKeepsOnlyCurrentSources() {
        store.deleteMissing(KbSourceType.GRAMMAR_POINT, List.of(1L));

        assertThat(store.hashesOf(KbSourceType.GRAMMAR_POINT)).containsOnlyKeys(KbChunkStore.key(1, 0));
        assertThat(store.hashesOf(KbSourceType.VOCABULARY)).hasSize(1);
    }

    @Test
    void vectorsOfAnotherEmbeddingModelAreNeitherComparedNorKept() {
        jdbc.update("UPDATE kb_chunk SET embedding_model = 'gemini:gemini-embedding-001:768' WHERE source_id = 1");

        List<RetrievedChunk> found = store.search(ChunkScope.library(), axis(0), null, 20);

        assertThat(found).extracting(RetrievedChunk::sourceId).doesNotContain(1L);
        assertThat(store.hashesOf(KbSourceType.GRAMMAR_POINT)).doesNotContainKey(KbChunkStore.key(1, 0));
    }

    @Test
    void keywordsStillFindChunksWhileTheyAreReEmbedded() {
        jdbc.update("UPDATE kb_chunk SET embedding_model = 'gemini:gemini-embedding-001:768' WHERE source_id = 1");

        List<RetrievedChunk> found = store.search(ChunkScope.library(), axis(5), "present | perfect", 20);

        assertThat(found).extracting(RetrievedChunk::sourceId).contains(1L);
    }

    @Test
    void withoutAQuestionVectorKeywordsAloneFindSourcesUnderTheSameAccessRules() {
        List<RetrievedChunk> found = store.search(ChunkScope.libraryAndMaterials(Set.of(COURSE_A)), null,
                "present | perfect", 20);

        assertThat(found).extracting(RetrievedChunk::sourceId).contains(1L, 10L).doesNotContain(11L, 20L, 21L);
        assertThat(store.search(ChunkScope.library(), null, " ", 20)).isEmpty();
    }

    @Test
    void documentsEmbeddedWithAnotherModelAreFound() {
        Long user = jdbc.queryForObject("SELECT min(id) FROM users", Long.class);
        Long conversation = jdbc.queryForObject("""
                INSERT INTO ai_conversation (user_id, created_at, updated_at) VALUES (?, now(), now()) RETURNING id
                """, Long.class, user);
        Long document = jdbc.queryForObject("""
                INSERT INTO kb_document (kind, conversation_id, owner_id, title, file_type, status, created_at, updated_at)
                VALUES ('ATTACHMENT', ?, ?, 'notes.txt', 'TXT', 'READY', now(), now()) RETURNING id
                """, Long.class, conversation, user);
        store.replaceDocument(document, List.of(new KbChunk(KbSourceType.ATTACHMENT, document + 500_000, 0, document,
                document, null, conversation, "notes.txt", 1, 1, null, null, "since and for", "h", axis(3))));

        assertThat(store.embeddedWithCurrentModel(document)).isTrue();
        assertThat(store.documentsWithOtherModel()).doesNotContain(document);
        assertThat(store.search(ChunkScope.attachments(conversation), axis(3), "since", 5))
                .extracting(RetrievedChunk::fileType).containsOnly(TutorFileType.TXT);

        jdbc.update("UPDATE kb_chunk SET embedding_model = 'gemini:gemini-embedding-001:768' WHERE document_id = ?",
                document);

        assertThat(store.embeddedWithCurrentModel(document)).isFalse();
        assertThat(store.documentsWithOtherModel()).contains(document);
    }

    private static KbChunk library(KbSourceType type, long id, String grammarCode, String content, int axis) {
        return new KbChunk(type, id, 0, id, null, null, null, content, null, null, "B1", grammarCode, content,
                "h" + id, axis(axis));
    }

    private static KbChunk material(long id, long courseId, String content, int axis) {
        return new KbChunk(KbSourceType.MATERIAL, id, 0, id, null, courseId, null, "Unit 3.pdf", 1, 2, null, null,
                content, "h" + id, axis(axis));
    }

    private static KbChunk attachment(long id, long conversationId, String content, int axis) {
        return new KbChunk(KbSourceType.ATTACHMENT, id, 0, id, null, null, conversationId, "notes.pdf", 1, 1, null,
                null, content, "h" + id, axis(axis));
    }

    private static float[] axis(int index) {
        float[] vector = new float[DIMENSIONS];
        vector[index] = 1;
        vector[DIMENSIONS - 1] = 0.1f;
        return vector;
    }
}
