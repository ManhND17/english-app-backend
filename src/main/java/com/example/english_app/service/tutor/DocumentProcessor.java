package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorDocumentStatus;
import com.example.english_app.entity.tutor.TutorDocument;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.KbChunk;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import com.example.english_app.service.tutor.DocumentChunker.Piece;
import com.example.english_app.service.tutor.TextExtractor.Extracted;
import com.example.english_app.service.tutor.port.MaterialContentPort;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reads documents into the knowledge base (design §2.2). The queue lives in kb_document.status, so PENDING rows left
 * by a restart are picked up again; an attachment's bytes are only held in memory and must be uploaded again then.
 */
@Slf4j
@Service
public class DocumentProcessor {

    private final TutorDocumentRepository documents;
    private final KbChunkStore chunks;
    private final EmbeddingClient embeddings;
    private final TextExtractor extractor;
    private final MaterialContentPort materials;
    private final TutorEvents events;
    private final TutorProperties properties;
    private final TransactionTemplate transactions;
    private final ExecutorService workers;
    private final ExecutorService extraction;
    private final Map<Long, byte[]> attachmentBytes = new ConcurrentHashMap<>();
    private final AtomicLong pendingBytes = new AtomicLong();

    public DocumentProcessor(TutorDocumentRepository documents, KbChunkStore chunks, EmbeddingClient embeddings,
            TextExtractor extractor, MaterialContentPort materials, TutorEvents events, TutorProperties properties,
            TransactionTemplate transactions) {
        this.documents = documents;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.extractor = extractor;
        this.materials = materials;
        this.events = events;
        this.properties = properties;
        this.transactions = transactions;
        AtomicInteger counter = new AtomicInteger();
        this.workers = Executors.newFixedThreadPool(properties.getDocument().getConcurrentProcessing(), runnable -> {
            Thread thread = new Thread(runnable, "tutor-document-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.extraction = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "tutor-extract-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    public boolean active() {
        return properties.isEnabled() && properties.getWorker().isEnabled();
    }

    public void enqueue(long documentId) {
        if (active()) {
            workers.execute(() -> process(documentId));
        }
    }

    /**
     * Makes room for an upload's bytes, which stay in memory until read; call before storing the document, and
     * {@link #release} if it is not enqueued after all.
     *
     * @throws com.example.english_app.exception.AppException TUTOR_OVERLOADED past tutor.attachment.max-pending-bytes
     */
    public void reserve(long size) {
        if (pendingBytes.addAndGet(size) > properties.getAttachment().getMaxPendingBytes()) {
            pendingBytes.addAndGet(-size);
            throw new AppException(ErrorCode.TUTOR_OVERLOADED, TutorGuard.RETRY_BUSY);
        }
    }

    public void release(long size) {
        pendingBytes.addAndGet(-size);
    }

    public long pendingBytes() {
        return pendingBytes.get();
    }

    /** The bytes must have been {@link #reserve reserved}; they are released once the file is read. */
    public void enqueueAttachment(long documentId, byte[] bytes) {
        attachmentBytes.put(documentId, bytes);
        if (active()) {
            workers.execute(() -> process(documentId));
        } else {
            dropBytes(documentId);
        }
    }

    private void dropBytes(long documentId) {
        byte[] bytes = attachmentBytes.remove(documentId);
        if (bytes != null) {
            release(bytes.length);
        }
    }

    /** Runs {@code work} on the document workers, off the caller's transaction. */
    public void submit(Runnable work) {
        if (active()) {
            workers.execute(work);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resumePending() {
        if (active()) {
            documents.findIdsByStatus(TutorDocumentStatus.PENDING).forEach(this::enqueue);
        }
    }

    void process(long documentId) {
        try {
            Integer claimed = transactions.execute(status -> documents.claim(documentId, AppTimeZone.now(),
                    TutorDocumentStatus.PENDING, TutorDocumentStatus.PROCESSING));
            if (claimed == null || claimed == 0) {
                return;
            }
            TutorDocument document = documents.findById(documentId).orElse(null);
            if (document == null) {
                return;
            }
            try {
                read(document);
            } catch (Exception e) {
                log.warn("Tutor document processing failed: documentId={}, kind={}", documentId, document.getKind(),
                        e);
                finish(documentId, TutorDocumentStatus.FAILED, failure(e), null);
            }
        } finally {
            dropBytes(documentId);
        }
    }

    private void read(TutorDocument document) throws Exception {
        byte[] bytes = bytes(document);
        String hash = TutorText.sha256(bytes);
        if (hash.equals(document.getFileHash()) && document.getExtractedText() != null) {
            if (chunks.embeddedWithCurrentModel(document.getId())) {
                chunks.retitleDocument(document.getId(), TutorText.shorten(document.getTitle(), 300));
            } else {
                writeChunks(document, TextExtractor.pagesOf(document.getExtractedText()));
            }
            finish(document.getId(), TutorDocumentStatus.READY, null, null);
            return;
        }
        TutorProperties.Document limits = properties.getDocument();
        Extracted extracted = extractWithin(limits.getExtractionTimeout(),
                () -> extractor.extract(document.getFileType(), bytes, limits.getMaxPages(), limits.getMaxChars()));
        Extraction result = new Extraction(hash, extracted.pages().size(), extracted.chars(), extracted.truncated(),
                extracted.marked());
        if (letters(extracted) < limits.getMinTextChars()) {
            chunks.replaceDocument(document.getId(), List.of());
            finish(document.getId(), TutorDocumentStatus.NO_TEXT, null, result);
            return;
        }
        writeChunks(document, extracted.pages());
        finish(document.getId(), TutorDocumentStatus.READY, null, result);
    }

    /**
     * Embeds READY documents whose chunks were written by another embedding model, from the text kept in
     * kb_document: no file is downloaded again, and attachments work although their bytes are gone.
     */
    public void reembedOtherModel() {
        for (Long documentId : chunks.documentsWithOtherModel()) {
            submit(() -> reembed(documentId));
        }
    }

    private void reembed(long documentId) {
        TutorDocument document = documents.findById(documentId).orElse(null);
        if (document == null || document.getStatus() != TutorDocumentStatus.READY
                || document.getExtractedText() == null || chunks.embeddedWithCurrentModel(documentId)) {
            return;
        }
        try {
            writeChunks(document, TextExtractor.pagesOf(document.getExtractedText()));
        } catch (RuntimeException e) {
            log.warn("Re-embedding tutor document failed: documentId={}", documentId, e);
        }
    }

    private void writeChunks(TutorDocument document, List<TextExtractor.Page> pages) {
        TutorProperties.Document limits = properties.getDocument();
        List<Piece> pieces = DocumentChunker.chunk(pages, limits.getChunkChars(), limits.getChunkOverlapChars());
        List<float[]> vectors = embeddings.embedDocuments(pieces.stream()
                .map(piece -> document.getTitle() + "\n" + piece.text()).toList());
        List<KbChunk> embedded = new ArrayList<>(pieces.size());
        boolean material = document.getKind() == TutorDocumentKind.MATERIAL;
        for (int i = 0; i < pieces.size(); i++) {
            Piece piece = pieces.get(i);
            embedded.add(new KbChunk(material ? KbSourceType.MATERIAL : KbSourceType.ATTACHMENT, document.getId(), i,
                    material ? document.getMaterialId() : document.getId(), document.getId(), document.getCourseId(),
                    document.getConversationId(), TutorText.shorten(document.getTitle(), 300), piece.pageFrom(),
                    piece.pageTo(), null, null, piece.text(), TutorText.sha256(piece.text()), vectors.get(i)));
        }
        chunks.replaceDocument(document.getId(), embedded);
    }

    private byte[] bytes(TutorDocument document) {
        if (document.getKind() == TutorDocumentKind.MATERIAL) {
            return materials.content(document.getMaterialId());
        }
        byte[] bytes = attachmentBytes.get(document.getId());
        if (bytes == null) {
            throw new IllegalStateException("Attachment bytes are gone (server restarted); upload the file again");
        }
        return bytes;
    }

    private record Extraction(String hash, int pageCount, int charCount, boolean truncated, String text) {
    }

    private void finish(long documentId, TutorDocumentStatus status, String error, Extraction extraction) {
        TutorDocument saved = transactions.execute(tx -> {
            TutorDocument document = documents.findById(documentId).orElse(null);
            if (document == null) {
                return null;
            }
            document.setStatus(status);
            document.setError(error);
            if (extraction != null) {
                if (!extraction.hash().equals(document.getFileHash())) {
                    document.setSummary(null);
                    document.setSummaryFileHash(null);
                }
                document.setFileHash(extraction.hash());
                document.setPageCount(extraction.pageCount());
                document.setCharCount(extraction.charCount());
                document.setTruncated(extraction.truncated());
                document.setExtractedText(status == TutorDocumentStatus.READY ? extraction.text() : null);
            }
            return documents.save(document);
        });
        if (saved != null && saved.getKind() == TutorDocumentKind.ATTACHMENT && saved.getOwnerId() != null) {
            events.document(saved.getOwnerId(), saved.getId(), saved.getConversationId(), status,
                    saved.getPageCount(), Boolean.TRUE.equals(saved.getTruncated()));
        }
    }

    static int letters(Extracted extracted) {
        int count = 0;
        for (TextExtractor.Page page : extracted.pages()) {
            for (int i = 0; i < page.text().length(); i++) {
                if (Character.isLetter(page.text().charAt(i))) {
                    count++;
                }
            }
        }
        return count;
    }

    /** A crafted or broken file can keep a parser busy for minutes; the worker moves on after the timeout. */
    private Extracted extractWithin(Duration timeout, Callable<Extracted> read) throws Exception {
        Future<Extracted> future = extraction.submit(read);
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new TimeoutException("Reading the file took longer than " + timeout.toSeconds() + "s");
        } catch (ExecutionException e) {
            throw e.getCause() instanceof Exception cause ? cause : e;
        }
    }

    private static String failure(Exception e) {
        String message = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        return message.length() > 255 ? message.substring(0, 255) : message;
    }

    @PreDestroy
    public void close() {
        workers.shutdownNow();
        extraction.shutdownNow();
    }
}
