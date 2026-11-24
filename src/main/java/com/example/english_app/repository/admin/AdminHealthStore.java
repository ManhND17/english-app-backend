package com.example.english_app.repository.admin;

import com.example.english_app.entity.enums.SystemQueue;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;

/** Counts of the background queues and push deliveries for the admin's system health page. */
@Repository
@RequiredArgsConstructor
public class AdminHealthStore {

    /**
     * @param failed       rows that failed for good (dead letters); they stay until someone deals with them
     * @param stuck        waiting or running since before the cutoff
     * @param oldestWaiting when the oldest waiting row was created; null when none waits
     */
    public record QueueCounts(long waiting, long running, long failed, long stuck, LocalDateTime oldestWaiting) {
    }

    public record PushCounts(long deliveries, long sent, long invalidTokens, long pending) {
    }

    /**
     * How each table spells its states, and which columns say since when a row waits or runs. Every value is a
     * constant written here, never input, so it can go into the SQL text.
     */
    private record Spec(String table, String waiting, String running, String failed, String waitingSince,
                        String runningSince, String createdAt) {
    }

    private static final Map<SystemQueue, Spec> SPECS = Map.of(
            SystemQueue.LEARNING_EVENTS, new Spec("learning_events", "'PENDING'", "'PROCESSING'", "'FAILED'",
                    "created_at", "processing_started_at", "created_at"),
            SystemQueue.ROADMAP_GENERATION, new Spec("roadmap_generation_jobs", "'PENDING'", "'PROCESSING'",
                    "'FAILED'", "available_at", "locked_at", "created_at"),
            SystemQueue.NOTIFICATION_OUTBOX, new Spec("notification_outbox", "'PENDING'", "'PROCESSING'", "'FAILED'",
                    "available_at", "locked_at", "created_at"),
            SystemQueue.ACCOUNT_DELETION, new Spec("account_deletion_requests", "'PENDING'", "'PROCESSING'",
                    "'FAILED'", "available_at", "locked_at", "requested_at"),
            SystemQueue.SPEAKING_JOBS, new Spec("speaking_jobs", "'PENDING'", "'RUNNING'", "'FAILED'",
                    "available_at", "COALESCE(started_at, updated_at)", "created_at"),
            SystemQueue.PRONUNCIATION_XP_RETRY, new Spec("failed_jobs", "'PENDING'", "NULL", "'DEAD'",
                    "created_at", "created_at", "created_at"));

    private final NamedParameterJdbcTemplate jdbc;

    public QueueCounts queue(SystemQueue queue, LocalDateTime stuckBefore) {
        Spec spec = SPECS.get(queue);
        return jdbc.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE status = %2$s) AS waiting,
                       COUNT(*) FILTER (WHERE status = %3$s) AS running,
                       COUNT(*) FILTER (WHERE status = %4$s) AS failed,
                       COUNT(*) FILTER (WHERE (status = %2$s AND %5$s < :before)
                                           OR (status = %3$s AND %6$s < :before)) AS stuck,
                       MIN(%7$s) FILTER (WHERE status = %2$s) AS oldest_waiting
                FROM %1$s
                WHERE status IN (%2$s, %3$s, %4$s)
                """.formatted(spec.table(), spec.waiting(), spec.running(), spec.failed(), spec.waitingSince(),
                        spec.runningSince(), spec.createdAt()),
                new MapSqlParameterSource("before", stuckBefore),
                (rs, i) -> {
                    Timestamp oldest = rs.getTimestamp("oldest_waiting");
                    return new QueueCounts(rs.getLong("waiting"), rs.getLong("running"), rs.getLong("failed"),
                            rs.getLong("stuck"), oldest != null ? oldest.toLocalDateTime() : null);
                });
    }

    /** Deliveries of notifications created since {@code since}, one per device. */
    public PushCounts push(LocalDateTime since) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS deliveries,
                       COUNT(*) FILTER (WHERE d.status = 'SENT') AS sent,
                       COUNT(*) FILTER (WHERE d.status = 'INVALID') AS invalid_tokens,
                       COUNT(*) FILTER (WHERE d.status = 'PENDING') AS pending
                FROM notification_push_deliveries d
                JOIN notification_outbox o ON o.id = d.outbox_event_id
                WHERE o.created_at >= :since
                """, new MapSqlParameterSource("since", since),
                (rs, i) -> new PushCounts(rs.getLong("deliveries"), rs.getLong("sent"), rs.getLong("invalid_tokens"),
                        rs.getLong("pending")));
    }
}
