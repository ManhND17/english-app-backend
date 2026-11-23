package com.example.english_app.repository.subscription;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** Daily count of AI requests refused by the Free plan's limit, per learner. */
@Repository
@RequiredArgsConstructor
public class AiLimitHitStore {

    private final JdbcTemplate jdbcTemplate;

    public void record(Long userId, LocalDate day) {
        jdbcTemplate.update("""
                INSERT INTO ai_limit_hits (user_id, day, hits) VALUES (?, ?, 1)
                ON CONFLICT (user_id, day) DO UPDATE SET hits = ai_limit_hits.hits + 1
                """, userId, day);
    }

    public record Hit(Long userId, LocalDate day, int hits) {
    }

    /** Days in [from, to]. */
    public List<Hit> findBetween(LocalDate from, LocalDate to) {
        return jdbcTemplate.query("SELECT user_id, day, hits FROM ai_limit_hits WHERE day BETWEEN ? AND ?",
                (row, index) -> new Hit(row.getLong("user_id"), row.getObject("day", LocalDate.class),
                        row.getInt("hits")),
                from, to);
    }
}
