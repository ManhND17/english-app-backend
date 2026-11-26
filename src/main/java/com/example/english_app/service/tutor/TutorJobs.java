package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository.StaleAnswer;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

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
    private final TutorEvents events;
    private final TransactionTemplate transactions;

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

    /** Marks them FAILED and, once that is committed, tells each asker with tutor.error. */
    public int failStaleAnswers() {
        LocalDateTime now = AppTimeZone.now();
        List<StaleAnswer> stale = transactions.execute(status -> {
            List<StaleAnswer> found = messages.lockStale(now.minusMinutes(STALE_ANSWER_MINUTES));
            if (!found.isEmpty()) {
                messages.markFailed(found.stream().map(StaleAnswer::getId).toList(), TutorMessageStatus.FAILED, now);
            }
            return found;
        });
        for (StaleAnswer answer : stale) {
            events.error(new TutorEvents.Target(answer.getUserId(), answer.getConversationId(), answer.getId()),
                    ErrorCode.TUTOR_AI_UNAVAILABLE, answer.getContent());
        }
        return stale.size();
    }

    public int deleteExpiredAttachments() {
        return documents.deleteExpiredAttachments();
    }
}
