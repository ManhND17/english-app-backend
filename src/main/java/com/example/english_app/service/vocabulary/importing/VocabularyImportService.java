package com.example.english_app.service.vocabulary.importing;

import com.example.english_app.audit.AdminAudited;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.dto.request.vocabulary.VocabularyImportRow;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyImportBatchResponse;
import com.example.english_app.dto.response.vocabulary.VocabularyImportItemResponse;
import com.example.english_app.entity.content.ContentSource;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.VocabularyImportBatchStatus;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.VocabularyImportBatch;
import com.example.english_app.entity.vocabulary.VocabularyImportItem;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.content.ContentSourceRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportBatchRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportItemRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import com.example.english_app.service.vocabulary.VocabularyModerationService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Accepts a JSONL file produced by tools/vocab-pipeline. Every row is validated again here, stored as an import item,
 * and the valid ones are processed in the background into words that wait for review.
 */
@Service
@RequiredArgsConstructor
public class VocabularyImportService {

    private static final int MAX_ERROR_LENGTH = 500;

    private final VocabularyImportBatchRepository batchRepository;
    private final VocabularyImportItemRepository itemRepository;
    private final TopicRepository topicRepository;
    private final ContentSourceRepository contentSourceRepository;
    private final VocabularyImportProcessor processor;
    private final ContentAuthorAccess authorAccess;
    private final VocabularyContentProperties properties;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    record Line(int number, String text) {
    }

    @AdminAudited(action = AdminAuditAction.VOCABULARY_IMPORT_STARTED, targetId = "#result.id()",
            targetLabel = "#result.fileName()", detail = "#result.totalCount() + ' dòng'")
    public VocabularyImportBatchResponse importFile(MultipartFile file) {
        User actor = authorAccess.currentUser();
        String fileName = fileName(file);
        List<Line> lines = readLines(file);
        List<VocabularyImportItem> items = toItems(lines);
        Long batchId = transactionTemplate.execute(status -> {
            VocabularyImportBatch batch = batchRepository.save(VocabularyImportBatch.builder()
                    .fileName(fileName)
                    .status(VocabularyImportBatchStatus.RUNNING)
                    .totalCount(lines.size())
                    .createdBy(actor)
                    .build());
            items.forEach(item -> item.setBatch(batch));
            itemRepository.saveAll(items);
            return batch.getId();
        });
        processor.start(batchId);
        return getBatch(batchId);
    }

    @AdminAudited(action = AdminAuditAction.VOCABULARY_IMPORT_RETRIED, targetId = "#batchId",
            targetLabel = "#result.fileName()")
    public VocabularyImportBatchResponse retry(Long batchId) {
        if (!batchRepository.existsById(batchId)) {
            throw ErrorCode.VOCABULARY_IMPORT_BATCH_NOT_FOUND.toException();
        }
        if (processor.isRunning(batchId)) {
            throw ErrorCode.VOCABULARY_IMPORT_BATCH_RUNNING.toException();
        }
        transactionTemplate.executeWithoutResult(status -> {
            itemRepository.requeueFailed(batchId);
            batchRepository.markRunning(batchId);
        });
        processor.start(batchId);
        return getBatch(batchId);
    }

    public VocabularyImportBatchResponse getBatch(Long batchId) {
        VocabularyImportBatch batch = batchRepository.findWithCreatorById(batchId)
                .orElseThrow(ErrorCode.VOCABULARY_IMPORT_BATCH_NOT_FOUND::toException);
        return toResponses(List.of(batch)).get(0);
    }

    public PageResponse<VocabularyImportBatchResponse> listBatches(Pageable pageable) {
        Page<VocabularyImportBatch> page = batchRepository.findPage(pageable);
        return PageResponse.of(page, toResponses(page.getContent()));
    }

    public PageResponse<VocabularyImportItemResponse> listItems(Long batchId, VocabularyImportItemStatus status,
            Pageable pageable) {
        if (!batchRepository.existsById(batchId)) {
            throw ErrorCode.VOCABULARY_IMPORT_BATCH_NOT_FOUND.toException();
        }
        return PageResponse.of(itemRepository.findByBatch(batchId, status, pageable).map(item ->
                new VocabularyImportItemResponse(item.getId(), item.getLineNo(), item.getWord(), item.getStatus(),
                        item.getError(), item.getVocabularyId(), item.getProcessedAt())));
    }

    private String fileName(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ErrorCode.VOCABULARY_IMPORT_FILE_INVALID.toException();
        }
        if (file.getSize() > properties.getImporting().getMaxFileSize().toBytes()) {
            throw ErrorCode.VOCABULARY_IMPORT_TOO_LARGE.toException();
        }
        String original = Objects.requireNonNullElse(file.getOriginalFilename(), "");
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1).strip();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".jsonl")) {
            throw ErrorCode.VOCABULARY_IMPORT_FILE_INVALID.toException();
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    List<Line> readLines(MultipartFile file) {
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(file.getBytes()))
                    .toString();
        } catch (IOException e) {
            throw ErrorCode.VOCABULARY_IMPORT_FILE_INVALID.toException();
        }
        if (content.startsWith("﻿")) {
            content = content.substring(1);
        }
        String[] raw = content.split("\\R", -1);
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < raw.length; i++) {
            if (!raw[i].isBlank()) {
                lines.add(new Line(i + 1, raw[i].strip()));
            }
        }
        if (lines.isEmpty()) {
            throw ErrorCode.VOCABULARY_IMPORT_FILE_INVALID.toException();
        }
        if (lines.size() > properties.getImporting().getMaxRows()) {
            throw ErrorCode.VOCABULARY_IMPORT_TOO_LARGE.toException();
        }
        return lines;
    }

    List<VocabularyImportItem> toItems(List<Line> lines) {
        Map<Integer, VocabularyImportRow> rows = new HashMap<>();
        for (Line line : lines) {
            try {
                rows.put(line.number(), objectMapper.readValue(line.text(), VocabularyImportRow.class));
            } catch (JsonProcessingException | IllegalArgumentException e) {
                rows.put(line.number(), null);
            }
        }
        Set<Short> topicIds = existingTopicIds(rows.values().stream()
                .filter(Objects::nonNull).map(VocabularyImportRow::topicId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        Set<String> sourceCodes = contentSourceRepository.findAll().stream()
                .map(ContentSource::getCode).collect(Collectors.toSet());
        Map<String, Integer> firstLineOfWord = new HashMap<>();
        LocalDateTime now = AppTimeZone.now();

        List<VocabularyImportItem> items = new ArrayList<>();
        for (Line line : lines) {
            VocabularyImportRow row = rows.get(line.number());
            items.add(item(line, row, topicIds, sourceCodes, firstLineOfWord, now));
        }
        return items;
    }

    private VocabularyImportItem item(Line line, VocabularyImportRow row, Set<Short> topicIds, Set<String> sourceCodes,
            Map<String, Integer> firstLineOfWord, LocalDateTime now) {
        VocabularyImportItem.VocabularyImportItemBuilder item = VocabularyImportItem.builder().lineNo(line.number());
        if (row == null) {
            return closed(item, placeholderWord(line), VocabularyImportItemStatus.INVALID,
                    "Dòng không phải JSON hợp lệ của một từ vựng", now);
        }
        String word = row.word() == null || row.word().isBlank() ? placeholderWord(line) : truncate(row.word().strip(), 150);
        String violation = firstViolations(validator.validate(row));
        if (violation != null) {
            return closed(item, word, VocabularyImportItemStatus.INVALID, violation, now);
        }
        if (!topicIds.contains(row.topicId())) {
            return closed(item, word, VocabularyImportItemStatus.INVALID,
                    "Chủ đề " + row.topicId() + " không tồn tại", now);
        }
        String unknownSource = row.attribution() == null ? null : row.attribution().values().stream()
                .filter(code -> !sourceCodes.contains(code)).findFirst().orElse(null);
        if (unknownSource != null) {
            return closed(item, word, VocabularyImportItemStatus.INVALID,
                    "Nguồn " + truncate(unknownSource, 50) + " không có trong danh mục nguồn dữ liệu", now);
        }
        Integer firstLine = firstLineOfWord.putIfAbsent(word.toLowerCase(Locale.ROOT), line.number());
        if (firstLine != null) {
            return closed(item, word, VocabularyImportItemStatus.SKIPPED, "Trùng với dòng " + firstLine, now);
        }
        return item.word(word).payload(line.text()).status(VocabularyImportItemStatus.PENDING).build();
    }

    private Set<Short> existingTopicIds(Collection<Short> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        return topicRepository.findAllById(ids).stream().map(Topic::getId).collect(Collectors.toCollection(HashSet::new));
    }

    private static VocabularyImportItem closed(VocabularyImportItem.VocabularyImportItemBuilder item, String word,
            VocabularyImportItemStatus status, String error, LocalDateTime now) {
        return item.word(word).status(status).error(truncate(error, MAX_ERROR_LENGTH)).processedAt(now).build();
    }

    private static String firstViolations(Set<ConstraintViolation<VocabularyImportRow>> violations) {
        if (violations.isEmpty()) {
            return null;
        }
        return violations.stream()
                .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                .limit(3)
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
    }

    private static String placeholderWord(Line line) {
        return "(dòng " + line.number() + ")";
    }

    private static String truncate(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }

    private List<VocabularyImportBatchResponse> toResponses(List<VocabularyImportBatch> batches) {
        if (batches.isEmpty()) {
            return List.of();
        }
        Map<Long, Map<VocabularyImportItemStatus, Long>> counts = new HashMap<>();
        itemRepository.countByStatus(batches.stream().map(VocabularyImportBatch::getId).toList())
                .forEach(count -> counts
                        .computeIfAbsent(count.getBatchId(), id -> new EnumMap<>(VocabularyImportItemStatus.class))
                        .put(count.getStatus(), count.getTotal()));
        VocabularyContentProperties.Review review = properties.getReview();
        return batches.stream().map(batch -> {
            Map<VocabularyImportItemStatus, Long> byStatus = counts.getOrDefault(batch.getId(), Map.of());
            long created = byStatus.getOrDefault(VocabularyImportItemStatus.CREATED, 0L);
            User creator = batch.getCreatedBy();
            return VocabularyImportBatchResponse.builder()
                    .id(batch.getId())
                    .fileName(batch.getFileName())
                    .status(batch.getStatus())
                    .processing(processor.isRunning(batch.getId()))
                    .totalCount(batch.getTotalCount())
                    .pendingCount(byStatus.getOrDefault(VocabularyImportItemStatus.PENDING, 0L))
                    .createdCount(created)
                    .skippedCount(byStatus.getOrDefault(VocabularyImportItemStatus.SKIPPED, 0L))
                    .failedCount(byStatus.getOrDefault(VocabularyImportItemStatus.FAILED, 0L))
                    .invalidCount(byStatus.getOrDefault(VocabularyImportItemStatus.INVALID, 0L))
                    .manualReviewedCount(batch.getManualReviewedCount())
                    .requiredSampleCount(VocabularyModerationService.requiredSample(created,
                            review.getBulkSamplePercent(), review.getBulkSampleMin()))
                    .createdById(creator != null ? creator.getId() : null)
                    .createdByName(creator != null ? creator.getFullName() : null)
                    .createdAt(batch.getCreatedAt())
                    .finishedAt(batch.getFinishedAt())
                    .build();
        }).toList();
    }
}
