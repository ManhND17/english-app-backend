package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.adaptive.LearningEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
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

    /**
     * Vocabulary recall in a time window, from flashcard reviews (FAIR, GOOD and EASY count as remembered, as in
     * SpacedRepetition) and mini-game rounds (correct out of total).
     */
    @Query(value = """
            SELECT COUNT(*) AS events,
                   COALESCE(SUM(CASE WHEN event_type = 'VOCAB_REVIEWED' THEN 1
                                     ELSE COALESCE((payload ->> 'totalQuestions')::int, 0) END), 0) AS answered,
                   COALESCE(SUM(CASE WHEN event_type = 'VOCAB_REVIEWED'
                                     THEN CASE WHEN payload ->> 'rating' IN ('FAIR', 'GOOD', 'EASY') THEN 1 ELSE 0 END
                                     ELSE COALESCE((payload ->> 'correctCount')::int, 0) END), 0) AS remembered
            FROM learning_events
            WHERE student_id = :studentId
              AND event_type IN ('VOCAB_REVIEWED', 'VOCAB_ROUND_COMPLETED')
              AND occurred_at >= :from AND occurred_at < :to
            """, nativeQuery = true)
    VocabularyRecall summarizeVocabularyRecall(
            @Param("studentId") Long studentId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    interface VocabularyRecall {
        Long getEvents();

        Long getAnswered();

        Long getRemembered();
    }

    long countByStudentIdAndEventTypeAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            Long studentId, LearningEventType eventType, LocalDateTime from, LocalDateTime to);

    /** Events of several students, of the given types, in [from, to), newest first: the teachers' learning log. */
    @Query(value = "SELECT e FROM LearningEvent e WHERE e.studentId IN :studentIds AND e.eventType IN :types "
            + "AND e.occurredAt >= :from AND e.occurredAt < :to ORDER BY e.occurredAt DESC, e.seq DESC",
            countQuery = "SELECT COUNT(e) FROM LearningEvent e WHERE e.studentId IN :studentIds "
                    + "AND e.eventType IN :types AND e.occurredAt >= :from AND e.occurredAt < :to")
    Page<LearningEvent> findLog(@Param("studentIds") Collection<Long> studentIds,
            @Param("types") Collection<LearningEventType> types,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable pageable);

    /**
     * Words answered right at least minCorrect times since a moment: a flashcard or review-session word rated FAIR,
     * GOOD or EASY counts one (as in summarizeVocabularyRecall), a mini-game round counts its right answers, as it does
     * on student_vocabulary_progress.correct_count. A round's entity is its topic, so its word comes from the payload.
     */
    @Query(value = """
            SELECT word_id
            FROM (SELECT CASE WHEN event_type = 'VOCAB_REVIEWED' THEN entity_id
                              ELSE (payload ->> 'vocabularyId')::bigint END AS word_id,
                         CASE WHEN event_type = 'VOCAB_REVIEWED'
                              THEN CASE WHEN payload ->> 'rating' IN ('FAIR', 'GOOD', 'EASY') THEN 1 ELSE 0 END
                              ELSE COALESCE((payload ->> 'correctCount')::int, 0) END AS correct
                  FROM learning_events
                  WHERE student_id = :studentId
                    AND event_type IN ('VOCAB_REVIEWED', 'VOCAB_ROUND_COMPLETED')
                    AND occurred_at >= :since) answers
            WHERE word_id IN (:vocabularyIds)
            GROUP BY word_id
            HAVING SUM(correct) >= :minCorrect
            """, nativeQuery = true)
    List<Long> findVocabularyRememberedSince(
            @Param("studentId") Long studentId,
            @Param("vocabularyIds") Collection<Long> vocabularyIds,
            @Param("minCorrect") int minCorrect,
            @Param("since") LocalDateTime since);
}
