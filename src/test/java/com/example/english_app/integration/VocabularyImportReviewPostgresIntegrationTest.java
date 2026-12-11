package com.example.english_app.integration;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.enums.VocabularyImportBatchStatus;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import com.example.english_app.entity.enums.VocabularySource;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import com.example.english_app.entity.vocabulary.VocabularyImportItem;
import com.example.english_app.repository.content.ContentSourceRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportBatchRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportItemRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V164 schema and the import / review queries against real PostgreSQL. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIfEnvironmentVariable(
        named = "ONBOARDING_TEST_JDBC_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:55440/postgres")
class VocabularyImportReviewPostgresIntegrationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ONBOARDING_TEST_JDBC_URL"));
        registry.add("spring.datasource.username",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_USER", "postgres"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("ONBOARDING_TEST_DB_PASSWORD", "postgres"));
    }

    @Autowired private VocabularyRepository vocabularies;
    @Autowired private VocabularyImportBatchRepository batches;
    @Autowired private VocabularyImportItemRepository items;
    @Autowired private TopicRepository topics;
    @Autowired private ContentSourceRepository contentSources;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void contentSourcesAreSeededInDisplayOrder() {
        assertThat(contentSources.findByIsActiveTrueOrderBySortOrderAscCodeAsc())
                .extracting(source -> source.getCode())
                .containsSubsequence("CEFR_J", "OCTANOVE", "WIKTIONARY", "IPA_DICT", "AZURE_TTS");
    }

    @Test
    void rejectedIsAnAllowedStatusAndUnknownSourcesAreRefused() {
        Vocabulary word = vocabularies.saveAndFlush(word("it-rejected", null, EnumSet.noneOf(VocabularyQualityFlag.class)));

        jdbc.update("UPDATE vocabulary SET status = 'REJECTED' WHERE id = ?", word.getId());
        assertThatThrownBy(() -> jdbc.update("UPDATE vocabulary SET source = 'SCRAPED' WHERE id = ?", word.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void qualityFlagsAreStoredAsTextAndNullWhenThereIsNone() {
        Vocabulary flagged = vocabularies.saveAndFlush(word("it-flagged", null,
                EnumSet.of(VocabularyQualityFlag.TOPIC_UNCERTAIN, VocabularyQualityFlag.AI_GENERATED)));
        Vocabulary clean = vocabularies.saveAndFlush(word("it-clean", null, EnumSet.noneOf(VocabularyQualityFlag.class)));

        assertThat(jdbc.queryForObject("SELECT quality_flags FROM vocabulary WHERE id = ?", String.class, flagged.getId()))
                .isEqualTo("AI_GENERATED,TOPIC_UNCERTAIN");
        assertThat(jdbc.queryForObject("SELECT quality_flags FROM vocabulary WHERE id = ?", String.class, clean.getId()))
                .isNull();
        entityManager.clear();
        assertThat(vocabularies.findById(flagged.getId()).orElseThrow().getQualityFlags())
                .containsExactly(VocabularyQualityFlag.AI_GENERATED, VocabularyQualityFlag.TOPIC_UNCERTAIN);
    }

    @Test
    void reviewQueueFiltersByBatchAndFlags() {
        VocabularyImportBatch batch = batches.saveAndFlush(batch());
        Vocabulary flagged = vocabularies.saveAndFlush(word("it-queue-flagged", batch,
                EnumSet.of(VocabularyQualityFlag.AI_GENERATED)));
        Vocabulary clean = vocabularies.saveAndFlush(word("it-queue-clean", batch, EnumSet.noneOf(VocabularyQualityFlag.class)));
        vocabularies.saveAndFlush(word("it-queue-other", null, EnumSet.noneOf(VocabularyQualityFlag.class)));

        assertThat(queue(batch.getId(), null)).containsExactlyInAnyOrder(flagged.getId(), clean.getId());
        assertThat(queue(batch.getId(), true)).containsExactly(flagged.getId());
        assertThat(queue(batch.getId(), false)).containsExactly(clean.getId());
        assertThat(vocabularies.findAllForReview(List.of(clean.getId(), flagged.getId())))
                .extracting(Vocabulary::getId).containsExactly(flagged.getId(), clean.getId());
    }

    @Test
    void reviewQueueFiltersBySourceCodeRecordedInAttribution() {
        VocabularyImportBatch batch = batches.saveAndFlush(batch());
        Vocabulary wiktionary = word("it-src-wik", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        wiktionary.setAttributionJson("{\"word\": \"CEFR_J\", \"definitionVi\": \"WIKTIONARY\"}");
        Vocabulary ai = word("it-src-ai", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        ai.setAttributionJson("{\"word\": \"CEFR_J\", \"definitionVi\": \"AI_ASSISTED\"}");
        Vocabulary none = word("it-src-none", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        vocabularies.saveAllAndFlush(List.of(wiktionary, ai, none));

        assertThat(queueBySource(batch.getId(), "WIKTIONARY")).containsExactly(wiktionary.getId());
        assertThat(queueBySource(batch.getId(), "CEFR_J")).containsExactlyInAnyOrder(wiktionary.getId(), ai.getId());
        assertThat(queueBySource(batch.getId(), "AI_ASSISTED")).containsExactly(ai.getId());
        assertThat(queueBySource(batch.getId(), "definitionVi")).isEmpty();
        assertThat(queueBySource(batch.getId(), null)).hasSize(3);
    }

    @Test
    void importItemsAreCountedRequeuedAndTheSampleCounterIncrements() {
        VocabularyImportBatch batch = batches.saveAndFlush(batch());
        item(batch, 1, VocabularyImportItemStatus.CREATED);
        item(batch, 2, VocabularyImportItemStatus.FAILED);
        item(batch, 3, VocabularyImportItemStatus.PENDING);
        item(batch, 4, VocabularyImportItemStatus.INVALID);

        Map<VocabularyImportItemStatus, Long> counts = items.countByStatus(List.of(batch.getId())).stream()
                .collect(Collectors.toMap(VocabularyImportItemRepository.StatusCount::getStatus,
                        VocabularyImportItemRepository.StatusCount::getTotal));
        assertThat(counts).containsOnly(
                Map.entry(VocabularyImportItemStatus.CREATED, 1L),
                Map.entry(VocabularyImportItemStatus.FAILED, 1L),
                Map.entry(VocabularyImportItemStatus.PENDING, 1L),
                Map.entry(VocabularyImportItemStatus.INVALID, 1L));

        assertThat(items.requeueFailed(batch.getId())).isEqualTo(1);
        assertThat(items.findPendingIds(batch.getId(), PageRequest.of(0, 10))).hasSize(2);

        batches.incrementManualReviewed(batch.getId());
        entityManager.clear();
        assertThat(batches.findWithCreatorById(batch.getId()).orElseThrow().getManualReviewedCount()).isEqualTo(1);
    }

    @Test
    void deletingABatchKeepsItsWords() {
        VocabularyImportBatch batch = batches.saveAndFlush(batch());
        Vocabulary word = vocabularies.saveAndFlush(word("it-orphan", batch, EnumSet.noneOf(VocabularyQualityFlag.class)));

        jdbc.update("DELETE FROM vocabulary_import_batches WHERE id = ?", batch.getId());

        assertThat(jdbc.queryForObject("SELECT import_batch_id FROM vocabulary WHERE id = ?", Long.class, word.getId()))
                .isNull();
    }

    private List<Long> queueBySource(Long batchId, String sourceCode) {
        return vocabularies.filterVocabularies(null, null, VocabularyStatus.PENDING_REVIEW, null, batchId, null, null, null,
                        sourceCode, false, null, PageRequest.of(0, 20))
                .map(Vocabulary::getId).getContent();
    }

    private List<Long> queue(Long batchId, Boolean flagged) {
        return vocabularies.filterVocabularies(null, null, VocabularyStatus.PENDING_REVIEW, null, batchId, null, null, flagged,
                        null, false, null, PageRequest.of(0, 20))
                .map(Vocabulary::getId).getContent();
    }

    @Test
    void partOfSpeechFilterMatchesWholeCodesAndKeepsOrder() {
        VocabularyImportBatch batch = batches.saveAndFlush(batch());
        Vocabulary verb = word("it-pos-verb", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        verb.setPartsOfSpeech(new java.util.ArrayList<>(List.of(PartOfSpeech.VERB, PartOfSpeech.NOUN)));
        Vocabulary phrasal = word("it-pos-phrasal", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        phrasal.setPartsOfSpeech(new java.util.ArrayList<>(List.of(PartOfSpeech.PHRASAL_VERB)));
        Vocabulary none = word("it-pos-none", batch, EnumSet.noneOf(VocabularyQualityFlag.class));
        vocabularies.saveAllAndFlush(List.of(verb, phrasal, none));
        entityManager.clear();

        assertThat(posQueue(batch.getId(), PartOfSpeech.VERB, null)).containsExactly(verb.getId());
        assertThat(posQueue(batch.getId(), PartOfSpeech.PHRASAL_VERB, null)).containsExactly(phrasal.getId());
        assertThat(posQueue(batch.getId(), null, true)).containsExactly(none.getId());
        assertThat(jdbc.queryForObject("SELECT part_of_speech FROM vocabulary WHERE id = ?", String.class, verb.getId()))
                .isEqualTo("VERB,NOUN");
        assertThat(vocabularies.findById(verb.getId()).orElseThrow().getPartsOfSpeech())
                .containsExactly(PartOfSpeech.VERB, PartOfSpeech.NOUN);
    }

    private List<Long> posQueue(Long batchId, PartOfSpeech partOfSpeech, Boolean posMissing) {
        return vocabularies.filterVocabularies(null, null, VocabularyStatus.PENDING_REVIEW, null, batchId,
                        partOfSpeech == null ? null : partOfSpeech.name(), posMissing, null, null, false, null, PageRequest.of(0, 20))
                .map(Vocabulary::getId).getContent();
    }

    private Vocabulary word(String prefix, VocabularyImportBatch batch, EnumSet<VocabularyQualityFlag> flags) {
        Topic topic = topics.findAll(PageRequest.of(0, 1)).getContent().get(0);
        return Vocabulary.builder()
                .word(prefix + "-" + UUID.randomUUID())
                .topic(topic)
                .ipaTranscription("/x/")
                .cefrLevel(CefrLevel.B1)
                .definitionVi("nghĩa")
                .audioUsUrl("https://cdn.test/x.mp3")
                .exampleSentencesJson("[]")
                .status(VocabularyStatus.PENDING_REVIEW)
                .source(batch != null ? VocabularySource.IMPORTED : VocabularySource.MANUAL)
                .importBatch(batch)
                .qualityFlags(flags)
                .build();
    }

    private static VocabularyImportBatch batch() {
        return VocabularyImportBatch.builder()
                .fileName("it.jsonl")
                .status(VocabularyImportBatchStatus.RUNNING)
                .totalCount(4)
                .build();
    }

    private void item(VocabularyImportBatch batch, int line, VocabularyImportItemStatus status) {
        items.saveAndFlush(VocabularyImportItem.builder()
                .batch(batch)
                .lineNo(line)
                .word("w" + line)
                .payload("{}")
                .status(status)
                .build());
    }
}
