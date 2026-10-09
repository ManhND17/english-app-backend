package com.example.english_app.scheduler;

import com.example.english_app.entity.notification.NotificationOutboxEvent;
import com.example.english_app.service.notification.NotificationOutboxService;
import com.example.english_app.service.notification.NotificationService;
import com.example.english_app.service.notification.NotificationPushDeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import java.util.List;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import com.example.english_app.service.notification.NotificationOutboxEventCreatedEvent;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationOutboxScheduler {
    private final NotificationOutboxService outboxService;
    private final NotificationService notificationService;
    private final NotificationPushDeliveryService pushDeliveryService;
    @Value("${notification.outbox.max-events-per-poll:50}")
    private int maxEventsPerPoll;

    @Scheduled(fixedDelayString = "${notification.outbox.poll-ms:1800000}")
    public void dispatchPendingNotifications() {
        for (int index = 0; index < maxEventsPerPoll; index++) {
            List<NotificationOutboxEvent> claimed = outboxService.claimBatch(1);
            if (claimed.isEmpty()) break;
            NotificationOutboxEvent event = claimed.getFirst();
            try {
                notificationService.sendFromOutbox(event);
                pushDeliveryService.deliver(event);
                outboxService.markSent(event);
            } catch (Exception exception) {
                log.warn("Notification outbox delivery failed: eventId={}", event.getId(), exception);
                outboxService.markFailure(event, exception);
            }
        }
    }

    // AFTER_COMMIT: the outbox row is only claimable once the enqueuing transaction commits.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Async
    public void triggerOnNewJob(NotificationOutboxEventCreatedEvent ignored) {
        dispatchPendingNotifications();
    }
}
