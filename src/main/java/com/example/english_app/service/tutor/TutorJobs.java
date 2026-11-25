package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TutorJobs {

    /** An answer still STREAMING after this long lost its instance (restart, crash). */
    static final long STALE_ANSWER_MINUTES = 5;

    private final KnowledgeIndexer indexer;
    private final TutorDocumentService documents;
    private final DocumentProcessor processor;
    private final TutorMessageRepository messages;
    private final TutorProperties properties;

    public boolean workerActive() {
        return properties.isEnabled() && properties.getWorker().isEnabled();
    }

    public void refreshKnowledge() {
        if (!workerActive()) {
            return;
        }
        try {
            indexer.reindex();
        } catch (RuntimeException e) {
            log.warn("Tutor knowledge indexing failed", e);
        }
        try {
            documents.sweepMaterials();
        } catch (RuntimeException e) {
            log.warn("Tutor material sweep failed", e);
        }
    }

    public void reindexNow() {
        processor.submit(this::refreshKnowledge);
    }

    @Transactional
    public int failStaleAnswers() {
        LocalDateTime now = AppTimeZone.now();
        return messages.failStale(now.minusMinutes(STALE_ANSWER_MINUTES), now, TutorMessageStatus.STREAMING,
                TutorMessageStatus.FAILED);
    }

    public int deleteExpiredAttachments() {
        return documents.deleteExpiredAttachments();
    }
}
