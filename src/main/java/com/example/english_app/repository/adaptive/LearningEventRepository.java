package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearningEvent;
import com.example.english_app.entity.enums.LearningEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface LearningEventRepository extends JpaRepository<LearningEvent, UUID> {

    record FinalTestReminder(Long studentId, Integer roadmapVersion) {
    }

    List<LearningEvent> findByStudentIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            Long studentId, LocalDateTime from, LocalDateTime to);

    boolean existsByStudentIdAndEventTypeAndSourceReference(
            Long studentId, LearningEventType eventType, String sourceReference);

    @Query("""
            SELECT new com.example.english_app.repository.adaptive.LearningEventRepository$FinalTestReminder(
                u.id, ob.roadmapGenerationVersion)
            FROM StudentOnboarding ob
            JOIN ob.student u
            WHERE u.isActive = true
              AND u.deletedAt IS NULL
              AND ob.placementCefrLevel IS NOT NULL
              AND (ob.roadmapStatus IS NULL
                   OR ob.roadmapStatus NOT IN (
                       com.example.english_app.entity.enums.RoadmapGenerationStatus.PENDING,
                       com.example.english_app.entity.enums.RoadmapGenerationStatus.PROCESSING))
              AND EXISTS (
                  SELECT 1 FROM LearningEvent le
                  WHERE le.studentId = u.id
                    AND le.eventType = com.example.english_app.entity.enums.LearningEventType.ROADMAP_COMPLETED
                    AND le.sourceReference = CONCAT(CAST(u.id AS string), ':', CAST(ob.roadmapGenerationVersion AS string), ':ALL')
                    AND le.occurredAt <= :completedBefore)
              AND NOT EXISTS (
                  SELECT 1 FROM CourseAssessment ca
                  WHERE ca.studentId = u.id
                    AND ca.roadmapVersion = ob.roadmapGenerationVersion)
              AND NOT EXISTS (
                  SELECT 1 FROM NotificationOutboxEvent no
                  WHERE no.idempotencyKey = CONCAT('final-test-reminder:', CAST(u.id AS string), ':', CAST(ob.roadmapGenerationVersion AS string)))
            """)
    List<FinalTestReminder> findFinalTestReminders(@Param("completedBefore") LocalDateTime completedBefore);

    @Modifying
    @Query(value = """
            INSERT INTO learning_events (
                event_id, student_id, event_type, source, source_reference,
                skill, entity_type, entity_id, score, duration_seconds,
                duration_source, payload, schema_version, occurred_at,
                causation_event_id, status, attempt_count, next_retry_at)
            VALUES (
                :eventId, :studentId, :eventType, :source, :sourceReference,
                :skill, :entityType, :entityId, :score, :durationSeconds,
                :durationSource, CAST(:payload AS jsonb), :schemaVersion, :occurredAt,
                :causationEventId, 'PENDING', 0, :nextRetryAt)
            ON CONFLICT (student_id, source, source_reference, event_type) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("studentId") Long studentId,
            @Param("eventType") String eventType,
            @Param("source") String source,
            @Param("sourceReference") String sourceReference,
            @Param("skill") String skill,
            @Param("entityType") String entityType,
            @Param("entityId") Long entityId,
            @Param("score") Short score,
            @Param("durationSeconds") Integer durationSeconds,
            @Param("durationSource") String durationSource,
            @Param("payload") String payload,
            @Param("schemaVersion") Short schemaVersion,
            @Param("occurredAt") LocalDateTime occurredAt,
            @Param("causationEventId") UUID causationEventId,
            @Param("nextRetryAt") LocalDateTime nextRetryAt);
}
