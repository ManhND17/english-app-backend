package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.enums.MilestoneType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.UUID;

/** Atomic insert used by the event consumer; the unique key is the idempotency boundary. */
@Repository
@RequiredArgsConstructor
public class LearnerMilestoneStore {

    private final JdbcTemplate jdbcTemplate;

    public boolean insertIfAbsent(
            Long studentId,
            MilestoneType type,
            String key,
            LocalDateTime achievedAt,
            String payload,
            UUID sourceEventId) {
        int inserted = jdbcTemplate.update("""
                INSERT INTO learner_milestones
                    (student_id, milestone_type, milestone_key, achieved_at, payload, source_event_id)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT (student_id, milestone_type, milestone_key) DO NOTHING
                """, studentId, type.name(), key, achievedAt, payload, sourceEventId);
        return inserted == 1;
    }
}

