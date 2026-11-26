package com.example.english_app.service.adaptive;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.service.tutor.LearnerSnapshotService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TutorSnapshotInvalidationConsumerTest {

    private final LearnerSnapshotService snapshots = mock(LearnerSnapshotService.class);
    private final TutorSnapshotInvalidationConsumer consumer = new TutorSnapshotInvalidationConsumer(snapshots);
    private final LearningEvent event = mock(LearningEvent.class);

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void everyKindOfLearningDropsTheCachedSnapshot() {
        for (LearningEventType type : LearningEventType.values()) {
            assertThat(consumer.supports(type)).as(type.name()).isTrue();
        }
    }

    @Test
    void theSnapshotIsDroppedOnlyOnceTheLearnerModelIsCommitted() {
        when(event.getStudentId()).thenReturn(7L);
        TransactionSynchronizationManager.initSynchronization();

        consumer.apply(event);

        verify(snapshots, never()).evict(7L);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(snapshots).evict(7L);
    }

    @Test
    void outsideATransactionItIsDroppedAtOnce() {
        when(event.getStudentId()).thenReturn(7L);

        consumer.apply(event);

        verify(snapshots).evict(7L);
    }
}
