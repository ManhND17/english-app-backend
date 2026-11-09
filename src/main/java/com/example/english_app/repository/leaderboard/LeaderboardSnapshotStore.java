package com.example.english_app.repository.leaderboard;

import com.example.english_app.service.leaderboard.RankedEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class LeaderboardSnapshotStore {

    private static final int BATCH_SIZE = 1000;

    private final JdbcTemplate jdbc;

    /** Replaces the snapshot of that day, so re-running the daily job never duplicates or mixes rows. */
    @Transactional
    public void replace(String scope, Long courseId, String metric, String period, LocalDate date,
                        List<RankedEntry> entries) {
        jdbc.update("""
                DELETE FROM leaderboard_snapshots
                WHERE scope = ? AND COALESCE(course_id, 0) = COALESCE(?, 0) AND metric = ? AND period = ? AND snapshot_date = ?
                """, scope, courseId, metric, period, date);
        Long snapshotId = jdbc.queryForObject("""
                INSERT INTO leaderboard_snapshots (scope, course_id, metric, period, snapshot_date)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Long.class, scope, courseId, metric, period, date);
        jdbc.batchUpdate("INSERT INTO leaderboard_snapshot_entries (snapshot_id, user_id, rank, score) VALUES (?, ?, ?, ?)",
                entries, BATCH_SIZE, (ps, entry) -> {
                    ps.setLong(1, snapshotId);
                    ps.setLong(2, entry.userId());
                    ps.setInt(3, entry.rank());
                    ps.setLong(4, entry.score());
                });
    }

    /** Rank per user in the snapshot of exactly that day; empty when there is none. */
    @Transactional(readOnly = true)
    public Map<Long, Integer> ranksOn(String scope, Long courseId, String metric, String period, LocalDate date) {
        Map<Long, Integer> ranks = new HashMap<>();
        jdbc.query("""
                SELECT e.user_id, e.rank
                FROM leaderboard_snapshots s
                JOIN leaderboard_snapshot_entries e ON e.snapshot_id = s.id
                WHERE s.scope = ? AND COALESCE(s.course_id, 0) = COALESCE(?, 0)
                  AND s.metric = ? AND s.period = ? AND s.snapshot_date = ?
                """, rs -> {
            ranks.put(rs.getLong(1), rs.getInt(2));
        }, scope, courseId, metric, period, date);
        return ranks;
    }

    @Transactional
    public int deleteOlderThan(LocalDate cutoff) {
        return jdbc.update("DELETE FROM leaderboard_snapshots WHERE snapshot_date < ?", cutoff);
    }
}
