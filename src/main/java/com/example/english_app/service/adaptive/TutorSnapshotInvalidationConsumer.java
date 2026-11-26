package com.example.english_app.service.adaptive;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.service.adaptive.event.LearningEventConsumer;
import com.example.english_app.service.adaptive.event.LearningEventConsumerStage;
import com.example.english_app.service.tutor.LearnerSnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Any learning activity changes what the tutor knows about the student, so its cached snapshot is dropped. */
@Component
@RequiredArgsConstructor
public class TutorSnapshotInvalidationConsumer implements LearningEventConsumer {

    private final LearnerSnapshotService snapshots;

    @Override
    public LearningEventConsumerStage stage() {
        return LearningEventConsumerStage.PLAN_CACHE;
    }

    @Override
    public boolean supports(LearningEventType eventType) {
        return true;
    }

    @Override
    public void apply(LearningEvent event) {
        long studentId = event.getStudentId();
        // Evicting before the learner model commits would let a question in between cache the old values again.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    snapshots.evict(studentId);
                }
            });
        } else {
            snapshots.evict(studentId);
        }
    }
}
