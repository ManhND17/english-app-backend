package com.example.english_app.service.vocabulary.importing;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.vocabulary.VocabularyImportRow;
import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.enums.VocabularyQualityFlag;
import com.example.english_app.entity.enums.VocabularySource;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import com.example.english_app.entity.vocabulary.VocabularyImportItem;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportBatchRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportItemRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/** Short transactions around each imported word, so no database lock is held during the TTS and upload calls. */
@Component
@RequiredArgsConstructor
public class VocabularyImportStore {

    static final String ALREADY_EXISTS = "Từ đã có trong thư viện";

    private final VocabularyImportItemRepository itemRepository;
    private final VocabularyImportBatchRepository batchRepository;
    private final VocabularyRepository vocabularyRepository;
    private final TopicRepository topicRepository;
    private final ObjectMapper objectMapper;

    public record PendingItem(Long id, String word) {
    }

    @Transactional(readOnly = true)
    public List<Long> pendingIds(Long batchId, int limit) {
        return itemRepository.findPendingIds(batchId, PageRequest.of(0, limit));
    }

    @Transactional(readOnly = true)
    public Optional<PendingItem> pending(Long itemId) {
        return itemRepository.findById(itemId)
                .filter(item -> item.getStatus() == VocabularyImportItemStatus.PENDING)
                .map(item -> new PendingItem(item.getId(), item.getWord()));
    }

    @Transactional(readOnly = true)
    public boolean wordExists(String word) {
        return vocabularyRepository.existsByWordIgnoreCase(word);
    }

    /** Returns false when the word was not created (already in the library meanwhile, or its topic is gone). */
    @Transactional
    public boolean create(Long itemId, String audioUsUrl, String audioUkUrl) {
        VocabularyImportItem item = itemRepository.findById(itemId).orElse(null);
        if (item == null || item.getStatus() != VocabularyImportItemStatus.PENDING) {
            return false;
        }
        if (vocabularyRepository.existsByWordIgnoreCase(item.getWord())) {
            close(item, VocabularyImportItemStatus.SKIPPED, ALREADY_EXISTS);
            return false;
        }
        VocabularyImportRow row = read(item.getPayload());
        Optional<Topic> topic = topicRepository.findById(row.topicId());
        if (topic.isEmpty()) {
            close(item, VocabularyImportItemStatus.INVALID, "Chủ đề " + row.topicId() + " không còn tồn tại");
            return false;
        }
        Vocabulary saved = vocabularyRepository.save(vocabulary(row, topic.get(), item.getBatch(), audioUsUrl, audioUkUrl));
        item.setVocabularyId(saved.getId());
        close(item, VocabularyImportItemStatus.CREATED, null);
        return true;
    }

    @Transactional
    public void markSkipped(Long itemId, String reason) {
        itemRepository.findById(itemId).ifPresent(item -> close(item, VocabularyImportItemStatus.SKIPPED, reason));
    }

    @Transactional
    public void markFailed(Long itemId, String reason) {
        itemRepository.findById(itemId).ifPresent(item -> close(item, VocabularyImportItemStatus.FAILED, reason));
    }

    @Transactional
    public void finish(Long batchId) {
        batchRepository.markDone(batchId, AppTimeZone.now());
    }

    private Vocabulary vocabulary(VocabularyImportRow row, Topic topic, VocabularyImportBatch batch, String audioUsUrl,
            String audioUkUrl) {
        EnumSet<VocabularyQualityFlag> flags = row.qualityFlags() == null || row.qualityFlags().isEmpty()
                ? EnumSet.noneOf(VocabularyQualityFlag.class)
                : EnumSet.copyOf(row.qualityFlags());
        List<PartOfSpeech> partsOfSpeech = PartOfSpeech.parseList(row.partOfSpeech());
        if (partsOfSpeech.isEmpty()) {
            flags.add(VocabularyQualityFlag.POS_MISSING);
        }
        return Vocabulary.builder()
                .word(row.word().strip())
                .topic(topic)
                .partsOfSpeech(partsOfSpeech)
                .cefrLevel(row.cefrLevel())
                .ipaTranscription(row.ipaTranscription())
                .definitionVi(row.definitionVi())
                .nuanceNote(row.nuanceNote())
                .exampleSentencesJson(write(row.exampleSentences()))
                .collocationJson(row.collocations() == null || row.collocations().isEmpty()
                        ? null : write(row.collocations()))
                .audioUsUrl(audioUsUrl)
                .audioUkUrl(audioUkUrl)
                .status(VocabularyStatus.PENDING_REVIEW)
                .source(VocabularySource.IMPORTED)
                .attributionJson(row.attribution() == null || row.attribution().isEmpty()
                        ? null : write(row.attribution()))
                .qualityFlags(flags)
                .importBatch(batch)
                .createdBy(batch.getCreatedBy())
                .updatedBy(batch.getCreatedBy())
                .build();
    }

    private static void close(VocabularyImportItem item, VocabularyImportItemStatus status, String error) {
        item.setStatus(status);
        item.setError(error);
        item.setProcessedAt(AppTimeZone.now());
    }

    private VocabularyImportRow read(String payload) {
        try {
            return objectMapper.readValue(payload, VocabularyImportRow.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored import payload is not a valid row", e);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Import row part cannot be serialized", e);
        }
    }
}
