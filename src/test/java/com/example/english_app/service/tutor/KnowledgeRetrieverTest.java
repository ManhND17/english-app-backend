package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeRetrieverTest {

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
