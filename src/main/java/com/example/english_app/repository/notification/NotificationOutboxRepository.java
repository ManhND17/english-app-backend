package com.example.english_app.repository.notification;

import com.example.english_app.entity.notification.NotificationOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.time.LocalDateTime;
import com.example.english_app.entity.enums.OutboxEventStatus;
import org.springframework.data.jpa.repository.Modifying;

@Repository
public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxEvent, Long> {
        boolean existsByIdempotencyKey(String idempotencyKey);

        /**
         * Queues one notification unless its idempotency key is already queued: one atomic statement, so two
         * concurrent requests cannot both pass a check and break the UNIQUE key. Returns 1 if queued, 0 if not.
         * Times come from the app clock (Vietnam time), like the dispatcher compares them.
         */
        @Modifying
        @Query(value = "INSERT INTO notification_outbox (idempotency_key, recipient_id, notification_type, title, body, " +
                        "target, status, attempt_count, available_at, created_at) " +
                        "VALUES (:key, :recipientId, :type, :title, :body, CAST(:target AS jsonb), 'PENDING', 0, :now, :now) " +
                        "ON CONFLICT (idempotency_key) DO NOTHING", nativeQuery = true)
        int insertIfAbsent(@Param("key") String idempotencyKey, @Param("recipientId") Long recipientId,
                        @Param("type") String type, @Param("title") String title, @Param("body") String body,
                        @Param("target") String target, @Param("now") LocalDateTime now);

        @Modifying
        @Query("update NotificationOutboxEvent e set e.status = :status, e.lockedAt = null, " +
                        "e.claimToken = null, e.sentAt = :sentAt, e.lastError = :error, " +
                        "e.attemptCount = :attempts, e.availableAt = :availableAt " +
                        "where e.id = :id and e.status = 'PROCESSING' and e.claimToken = :claimToken")
        int completeClaim(@Param("id") Long id, @Param("claimToken") String claimToken,
                        @Param("status") OutboxEventStatus status,
                        @Param("sentAt") LocalDateTime sentAt, @Param("error") String error,
                        @Param("attempts") int attempts, @Param("availableAt") LocalDateTime availableAt);

        // available_at and locked_at are written from the app clock (LocalDateTime, Vietnam time), so they are
        // compared with the app clock too: CURRENT_TIMESTAMP follows the DB session time zone, which may be UTC
        // (e.g. through the Neon pooler) and would hold every new event back by 7 hours.
        @Query(value = "SELECT * FROM notification_outbox " +
                        "WHERE (status = 'PENDING' AND available_at <= :now) " +
                        "OR (status = 'PROCESSING' AND locked_at < :staleBefore) " +
                        "ORDER BY id LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
        List<NotificationOutboxEvent> lockDispatchableEvents(@Param("limit") int limit,
                        @Param("now") LocalDateTime now, @Param("staleBefore") LocalDateTime staleBefore);
}
