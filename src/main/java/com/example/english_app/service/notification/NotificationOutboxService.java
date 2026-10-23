package com.example.english_app.service.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.entity.enums.OutboxEventStatus;
import com.example.english_app.entity.notification.NotificationOutboxEvent;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.notification.NotificationOutboxRepository;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

@Service
@RequiredArgsConstructor
public class NotificationOutboxService {
    private static final int MAX_ATTEMPTS = 10;
    /** A PROCESSING claim older than this is taken as abandoned (the worker died) and handed out again. */
    private static final long STALE_LOCK_MINUTES = 5;

    private final NotificationOutboxRepository outboxRepository;
    private final UserRepository userRepository;
    private final org.springframework.context.ApplicationEventPublisher publisher;

    @Transactional
    public void enqueue(Long recipientId, NotificationType type, String title, String body, String idempotencyKey) {
        enqueue(recipientId, type, title, body, idempotencyKey, null);
    }

    /**
     * {@code target}: where tapping the notification leads, as {"route": ..., ids...}; each client maps the route to
     * its own screen. Kept on the notification and sent with the push.
     */
    @Transactional
    public void enqueue(Long recipientId, NotificationType type, String title, String body, String idempotencyKey,
                        JsonNode target) {
        if (outboxRepository.existsByIdempotencyKey(idempotencyKey)) {
            return;
        }
        User recipient = userRepository.getReferenceById(recipientId);
        outboxRepository.save(NotificationOutboxEvent.builder()
                .idempotencyKey(idempotencyKey)
                .recipient(recipient)
                .notificationType(type)
                .title(title)
                .body(body)
                .target(target)
                .status(OutboxEventStatus.PENDING)
                .availableAt(LocalDateTime.now())
                .build());
        publisher.publishEvent(new NotificationOutboxEventCreatedEvent(this));
    }

    /** The assignment, for its student: where a grade or a reminder leads. */
    public static ObjectNode assignmentTarget(Assignment assignment) {
        return target("ASSIGNMENT", "courseId", assignment.getCourse().getId(), "assignmentId", assignment.getId());
    }

    /** A notification target: {@code target("ASSIGNMENT", "courseId", 10, "assignmentId", 3)}. */
    public static ObjectNode target(String route, Object... params) {
        ObjectNode target = JsonNodeFactory.instance.objectNode().put("route", route);
        for (int i = 0; i + 1 < params.length; i += 2) {
            Object value = params[i + 1];
            if (value instanceof Number number) target.put((String) params[i], number.longValue());
            else if (value != null) target.put((String) params[i], value.toString());
        }
        return target;
    }

    @Transactional
    public List<NotificationOutboxEvent> claimBatch(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<NotificationOutboxEvent> events = outboxRepository.lockDispatchableEvents(limit, now,
                now.minusMinutes(STALE_LOCK_MINUTES));
        events.forEach(event -> {
            event.setStatus(OutboxEventStatus.PROCESSING);
            event.setLockedAt(now);
            event.setClaimToken(UUID.randomUUID().toString());
        });
        return events;
    }

    @Transactional
    public void markSent(NotificationOutboxEvent event) {
        outboxRepository.completeClaim(event.getId(), event.getClaimToken(), OutboxEventStatus.SENT,
                LocalDateTime.now(), null, event.getAttemptCount(), event.getAvailableAt());
    }


    @Transactional
    public void markFailure(NotificationOutboxEvent event, Exception exception) {
        int attempts = event.getAttemptCount() + 1;
        long delaySeconds = Math.min(3600, 1L << Math.min(attempts, 10));
        outboxRepository.completeClaim(event.getId(), event.getClaimToken(),
                attempts >= MAX_ATTEMPTS ? OutboxEventStatus.FAILED : OutboxEventStatus.PENDING,
                null, exception.getClass().getSimpleName(), attempts,
                LocalDateTime.now().plusSeconds(delaySeconds));
    }
}
