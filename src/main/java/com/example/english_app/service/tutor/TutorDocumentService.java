package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.FileType;
import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.entity.tutor.TutorConversation;
import com.example.english_app.entity.tutor.TutorDocument;
import com.example.english_app.event.TeachingMaterialChangedEvent;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.dto.response.tutor.TutorDocumentResponse;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import com.example.english_app.service.tutor.port.CourseAccessPort;
import com.example.english_app.service.tutor.port.MaterialContentPort;
import com.example.english_app.service.tutor.port.MaterialContentPort.MaterialInfo;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/** Course materials and attachments as tutor documents: who may read them and when they are read again. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TutorDocumentService {

    public static final String UNSUPPORTED = "UNSUPPORTED";
    private static final long STUCK_MINUTES = 30;

    private final TutorDocumentRepository documents;
    private final TutorConversationRepository conversations;
    private final MaterialContentPort materials;
    private final CourseAccessPort courseAccess;
    private final DocumentProcessor processor;
    private final TutorProperties properties;
    private final TransactionTemplate transactions;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMaterialChanged(TeachingMaterialChangedEvent event) {
        if (event.change() == TeachingMaterialChangedEvent.Change.DELETED || event.materialId() == null) {
            return;
        }
        // Off the committing thread: the after-commit phase cannot open a transaction of its own.
        processor.submit(() -> materials.find(event.materialId()).ifPresent(this::syncMaterial));
    }

    /**
     * Creates or updates the document of a material and queues it to be read. An unchanged file is detected by its
     * hash while reading, so a rename costs nothing.
     *
     * @return the document, or empty when the file type cannot be read
     */
    public Optional<TutorDocument> syncMaterial(MaterialInfo info) {
        TutorFileType type = readableType(info.fileType());
        if (type == null) {
            return Optional.empty();
        }
        TutorDocument document;
        try {
            document = transactions.execute(status -> {
                TutorDocument current = documents.findByMaterialId(info.materialId()).orElseGet(() ->
                        TutorDocument.builder()
                                .kind(TutorDocumentKind.MATERIAL)
                                .materialId(info.materialId())
                                .build());
                current.setCourseId(info.courseId());
                current.setOwnerId(info.uploaderId());
                current.setTitle(TutorText.shorten(info.title(), 300));
                current.setFileType(type);
                if (current.getStatus() != TutorDocumentStatus.PROCESSING) {
                    current.setStatus(TutorDocumentStatus.PENDING);
                    current.setAttempts(0);
                    current.setError(null);
                }
                return documents.save(current);
            });
        } catch (DataIntegrityViolationException e) {
            // Another instance created it at the same moment; its row is used.
            document = documents.findByMaterialId(info.materialId()).orElseThrow(() -> e);
        }
        if (document.getStatus() == TutorDocumentStatus.PENDING) {
            processor.enqueue(document.getId());
        }
        return Optional.of(document);
    }

    /** aiStatus of each material for the material lists; null values when the tutor is off. */
    public Map<Long, String> aiStatuses(Map<Long, FileType> fileTypeByMaterial) {
        Map<Long, String> statuses = new HashMap<>();
        if (!properties.isEnabled() || fileTypeByMaterial.isEmpty()) {
            return statuses;
        }
        Map<Long, TutorDocument> byMaterial = documents.findByMaterialIdIn(fileTypeByMaterial.keySet()).stream()
                .collect(Collectors.toMap(TutorDocument::getMaterialId, Function.identity()));
        fileTypeByMaterial.forEach((materialId, fileType) -> {
            TutorDocument document = byMaterial.get(materialId);
            if (readableType(fileType) == null) {
                statuses.put(materialId, UNSUPPORTED);
            } else {
                statuses.put(materialId, document == null ? TutorDocumentStatus.PENDING.name()
                        : document.getStatus().name());
            }
        });
        return statuses;
    }

    /** A document the user may read, or 404 without revealing that it exists. */
    public TutorDocument requireReadable(TutorUser user, long documentId) {
        TutorDocument document = documents.findById(documentId)
                .orElseThrow(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND::toException);
        if (!readable(user, document)) {
            throw ErrorCode.TUTOR_DOCUMENT_NOT_FOUND.toException();
        }
        return document;
    }

    public boolean readable(TutorUser user, TutorDocument document) {
        if (document.getKind() == TutorDocumentKind.MATERIAL) {
            return document.getCourseId() != null
                    && courseAccess.canRead(user.id(), user.role(), document.getCourseId());
        }
        return document.getConversationId() != null && conversations
                .findByIdAndUserId(document.getConversationId(), user.id()).isPresent();
    }

    public static void requireReady(TutorDocument document) {
        switch (document.getStatus()) {
            case READY -> {
            }
            case PENDING, PROCESSING -> throw ErrorCode.TUTOR_DOCUMENT_NOT_READY.toException();
            case NO_TEXT, FAILED -> throw ErrorCode.TUTOR_DOCUMENT_NO_TEXT.toException();
        }
    }

    public TutorDocumentResponse get(TutorUser user, long documentId) {
        return toResponse(requireReadable(user, documentId));
    }

    public TutorDocument materialDocument(TutorUser user, long materialId) {
        MaterialInfo info = materials.find(materialId).orElseThrow(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND::toException);
        if (!courseAccess.canRead(user.id(), user.role(), info.courseId())) {
            throw ErrorCode.TUTOR_DOCUMENT_NOT_FOUND.toException();
        }
        Optional<TutorDocument> existing = documents.findByMaterialId(materialId);
        if (existing.isPresent()) {
            return existing.get();
        }
        return syncMaterial(info).orElseThrow(ErrorCode.TUTOR_FILE_NOT_SUPPORTED::toException);
    }

    public TutorDocumentResponse uploadAttachment(TutorUser user, long conversationId, MultipartFile file) {
        TutorConversation conversation = conversations.findByIdAndUserId(conversationId, user.id())
                .orElseThrow(ErrorCode.TUTOR_CONVERSATION_NOT_FOUND::toException);
        if (file == null || file.isEmpty()) {
            throw ErrorCode.TUTOR_FILE_NOT_SUPPORTED.toException();
        }
        if (file.getSize() > properties.getAttachment().getMaxBytes()) {
            throw ErrorCode.TUTOR_FILE_TOO_LARGE.toException();
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ErrorCode.TUTOR_FILE_NOT_SUPPORTED.toException();
        }
        TutorFileType type = attachmentType(file.getOriginalFilename(), bytes);
        if (documents.countByConversationId(conversation.getId()) >= properties.getAttachment().getMaxPerConversation()) {
            throw ErrorCode.TUTOR_ATTACHMENT_LIMIT.toException();
        }
        LocalDateTime now = AppTimeZone.now();
        processor.reserve(bytes.length);
        TutorDocument document;
        try {
            document = transactions.execute(status -> documents.save(TutorDocument.builder()
                    .kind(TutorDocumentKind.ATTACHMENT)
                    .conversationId(conversation.getId())
                    .ownerId(user.id())
                    .title(TutorText.shorten(fileName(file.getOriginalFilename()), 300))
                    .fileType(type)
                    .status(TutorDocumentStatus.PENDING)
                    .expiresAt(now.plus(properties.getAttachment().getTtl()))
                    .build()));
        } catch (RuntimeException e) {
            processor.release(bytes.length);
            throw e;
        }
        processor.enqueueAttachment(document.getId(), bytes);
        return toResponse(document);
    }

    public List<TutorDocument> attachments(long conversationId) {
        return documents.findByConversationIdOrderById(conversationId);
    }

    /** Hourly: materials without a document (uploaded while the tutor was off) and failed reads get another try. */
    public void sweepMaterials() {
        Map<Long, MaterialInfo> readable = materials.listReadable().stream()
                .collect(Collectors.toMap(MaterialInfo::materialId, Function.identity()));
        Set<Long> known = documents.findByMaterialIdIn(readable.keySet()).stream()
                .map(TutorDocument::getMaterialId).collect(Collectors.toSet());
        readable.values().stream().filter(info -> !known.contains(info.materialId())).forEach(this::syncMaterial);
        LocalDateTime now = AppTimeZone.now();
        transactions.executeWithoutResult(status -> documents.requeueMaterials(now, now.minusMinutes(STUCK_MINUTES),
                properties.getDocument().getMaxAttempts(), TutorDocumentKind.MATERIAL, TutorDocumentStatus.PENDING,
                TutorDocumentStatus.FAILED, TutorDocumentStatus.PROCESSING));
        documents.findIdsByStatus(TutorDocumentStatus.PENDING).forEach(processor::enqueue);
        processor.reembedOtherModel();
    }

    public int deleteExpiredAttachments() {
        List<TutorDocument> expired = documents.findExpiredAttachments(AppTimeZone.now(), TutorDocumentKind.ATTACHMENT);
        transactions.executeWithoutResult(status -> documents.deleteAll(expired));
        return expired.size();
    }

    public TutorDocumentResponse toResponse(TutorDocument document) {
        return TutorDocumentResponse.builder()
                .id(document.getId())
                .kind(document.getKind())
                .materialId(document.getMaterialId())
                .courseId(document.getCourseId())
                .conversationId(document.getConversationId())
                .title(document.getTitle())
                .fileType(document.getFileType())
                .status(document.getStatus())
                .pageCount(document.getPageCount())
                .truncated(document.getTruncated())
                .hasSummary(document.getSummary() != null
                        && document.getSummaryFileHash() != null
                        && document.getSummaryFileHash().equals(document.getFileHash()))
                .expiresAt(document.getExpiresAt())
                .build();
    }

    public Map<Long, TutorDocument> byIds(Collection<Long> ids) {
        return documents.findAllById(ids).stream().collect(Collectors.toMap(TutorDocument::getId, Function.identity()));
    }

    static TutorFileType readableType(FileType fileType) {
        if (fileType == null) {
            return null;
        }
        return switch (fileType) {
            case PDF -> TutorFileType.PDF;
            case DOCX -> TutorFileType.DOCX;
            case PPTX -> TutorFileType.PPTX;
            case XLSX -> TutorFileType.XLSX;
            default -> null;
        };
    }

    public static final List<TutorFileType> ATTACHMENT_TYPES =
            List.of(TutorFileType.PDF, TutorFileType.DOCX, TutorFileType.PPTX, TutorFileType.TXT);

    /** By content, not by the name or Content-Type the client sent. */
    static TutorFileType attachmentType(String fileName, byte[] bytes) {
        String extension = extension(fileName);
        if (startsWith(bytes, "%PDF-")) {
            return TutorFileType.PDF;
        }
        if (startsWith(bytes, "PK\u0003\u0004")) {
            if ("docx".equals(extension)) {
                return TutorFileType.DOCX;
            }
            if ("pptx".equals(extension)) {
                return TutorFileType.PPTX;
            }
        }
        if ("txt".equals(extension) && isUtf8Text(bytes)) {
            return TutorFileType.TXT;
        }
        throw ErrorCode.TUTOR_FILE_NOT_SUPPORTED.toException();
    }

    private static boolean startsWith(byte[] bytes, String prefix) {
        byte[] expected = prefix.getBytes(StandardCharsets.ISO_8859_1);
        if (bytes.length < expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (bytes[i] != expected[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean isUtf8Text(byte[] bytes) {
        for (byte b : bytes) {
            if (b == 0) {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    private static String extension(String fileName) {
        if (fileName == null || fileName.lastIndexOf('.') < 0) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private static String fileName(String original) {
        if (original == null || original.isBlank()) {
            return "Tệp đính kèm";
        }
        String name = original.replace('\\', '/');
        return name.substring(name.lastIndexOf('/') + 1);
    }
}
