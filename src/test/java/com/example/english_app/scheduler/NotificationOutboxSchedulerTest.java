package com.example.english_app.scheduler;

import com.example.english_app.service.notification.NotificationOutboxEventCreatedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationOutboxSchedulerTest {

    @Test
    void newOutboxEventWakesDispatcherOnlyAfterCommit() throws Exception {
        var listener = NotificationOutboxScheduler.class
                .getMethod("triggerOnNewJob", NotificationOutboxEventCreatedEvent.class)
                .getAnnotation(TransactionalEventListener.class);
        assertThat(listener).isNotNull();
        assertThat(listener.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
    }
}
