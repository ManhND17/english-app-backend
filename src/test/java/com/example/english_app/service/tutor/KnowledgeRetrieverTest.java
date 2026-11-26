package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.repository.tutor.ChunkScope;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.KnowledgeRetriever.RetrievalOptions;
import com.example.english_app.service.tutor.port.CourseAccessPort;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KnowledgeRetrieverTest {

    private static final float[] VECTOR = {1f};
    private static final TutorUser STUDENT = new TutorUser(5, Role.STUDENT);

    private final KbChunkStore store = mock(KbChunkStore.class);
    private final EmbeddingClient embeddings = mock(EmbeddingClient.class);
    private final CourseAccessPort courses = mock(CourseAccessPort.class);
    private final KnowledgeRetriever retriever = new KnowledgeRetriever(store, embeddings, courses,
            new TutorMetrics(new SimpleMeterRegistry(), new TutorProperties()));

    @Test
    void everyPartRunsUnlessTheEvaluationSwitchesItOff() {
        when(embeddings.embedQuery(anyString())).thenReturn(VECTOR);
        when(store.search(any(ChunkScope.class), any(), any(), anyInt())).thenReturn(List.of());

        retriever.retrieve(STUDENT, "B1", "Present perfect là gì", null, null);

        verify(store).search(any(ChunkScope.class), any(float[].class), anyString(), anyInt());
        verify(store).relatedGrammar(anyCollection(), anyInt());
    }

    @Test
    void withoutTheVectorPartNoEmbeddingIsAskedFor() {
        when(store.search(any(ChunkScope.class), isNull(), anyString(), anyInt())).thenReturn(List.of());

        retriever.retrieve(STUDENT, "B1", "Present perfect là gì", null, null,
                new RetrievalOptions(false, true, false, false));

        verify(embeddings, never()).embedQuery(anyString());
    }

    @Test
    void withoutTheKeywordPartOnlyTheVectorIsSearched() {
        when(embeddings.embedQuery(anyString())).thenReturn(VECTOR);
        when(store.search(any(ChunkScope.class), any(float[].class), isNull(), anyInt())).thenReturn(List.of());

        retriever.retrieve(STUDENT, "B1", "Present perfect là gì", null, null,
                new RetrievalOptions(true, false, false, false));

        verify(store).search(any(ChunkScope.class), any(float[].class), isNull(), anyInt());
    }

    @Test
    void withoutTheRelationsPartNoRelatedGrammarIsAdded() {
        when(embeddings.embedQuery(anyString())).thenReturn(VECTOR);
        when(store.search(any(ChunkScope.class), any(), any(), anyInt())).thenReturn(List.of(
                new RetrievedChunk(1, KbSourceType.GRAMMAR_POINT, 1, 1, null, null, "t", null, null, "B1",
                        "PRESENT_SIMPLE", "c", null, 0.03)));

        retriever.retrieve(STUDENT, "B1", "Present simple là gì", null, null,
                new RetrievalOptions(true, true, true, false));

        verify(store, never()).relatedGrammar(anyCollection(), anyInt());
    }

    @Test
    void theLevelBoostChangesTheOrderOnlyWhenItIsOn() {
        RetrievedChunk higherScore = new RetrievedChunk(1, KbSourceType.GRAMMAR_POINT, 1, 1, null, null, "a", null,
                null, "C1", "A", "c", null, 0.033);
        RetrievedChunk atLevel = new RetrievedChunk(2, KbSourceType.GRAMMAR_POINT, 2, 2, null, null, "b", null, null,
                "B1", "B", "c", null, 0.030);
        when(embeddings.embedQuery(anyString())).thenReturn(VECTOR);
        when(store.search(any(ChunkScope.class), any(), any(), anyInt())).thenReturn(List.of(higherScore, atLevel));
        when(courses.readableCourseIds(5, Role.STUDENT)).thenReturn(Set.of());

        List<RetrievedChunk> boosted = retriever.retrieve(STUDENT, "B1", "q", null, null,
                new RetrievalOptions(true, true, true, false));
        List<RetrievedChunk> plain = retriever.retrieve(STUDENT, "B1", "q", null, null,
                new RetrievalOptions(true, true, false, false));

        assertThat(boosted).extracting(RetrievedChunk::id).containsExactly(2L, 1L);
        assertThat(plain).extracting(RetrievedChunk::id).containsExactly(1L, 2L);
    }

    @Test
    void contentAtOrJustAboveTheLearnersLevelRanksHigher() {
        assertThat(KnowledgeRetriever.boosted(chunk(KbSourceType.GRAMMAR_POINT, "B2"), "B1").score())
                .isGreaterThan(0.03);
        assertThat(KnowledgeRetriever.boosted(chunk(KbSourceType.GRAMMAR_POINT, "C1"), "B1").score())
                .isEqualTo(0.03);
    }

    @Test
    void aMissingLevelLeavesTheScoreAlone() {
        assertThat(KnowledgeRetriever.boosted(chunk(KbSourceType.GRAMMAR_POINT, "A2"), null).score()).isEqualTo(0.03);
        assertThat(KnowledgeRetriever.boosted(chunk(KbSourceType.MATERIAL, null), "B1").score()).isEqualTo(0.03);
        assertThat(KnowledgeRetriever.boosted(chunk(KbSourceType.VOCABULARY, null), "B1").score()).isEqualTo(0.03);
    }

    private static RetrievedChunk chunk(KbSourceType type, String cefr) {
        return new RetrievedChunk(1, type, 1, 1, null, null, "t", null, null, cefr, null, "c", null, 0.03);
    }
}
