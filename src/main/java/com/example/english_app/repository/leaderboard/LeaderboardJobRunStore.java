package com.example.english_app.repository.leaderboard;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class LeaderboardJobRunStore {

    private static final int MAX_ERROR_LENGTH = 500;

    private final JdbcTemplate jdbc;

    /** One row per job and day: a re-run restarts the same row instead of piling up history. */
    @Transactional
    public void start(String jobType, LocalDate runDate, boolean dryRun, LocalDateTime now) {
        jdbc.update("""
                INSERT INTO leaderboard_job_runs (job_type, run_date, status, dry_run, started_at)
                VALUES (?, ?, 'RUNNING', ?, ?)
                ON CONFLICT (job_type, run_date) DO UPDATE SET
                    status = 'RUNNING', dry_run = EXCLUDED.dry_run, started_at = EXCLUDED.started_at,
                    finished_at = NULL, error = NULL, global_notifications = 0, course_count = 0, course_notifications = 0
                """, jobType, runDate, dryRun, now);
    }

    public record JobRun(long id, String jobType, LocalDate runDate, String status, boolean dryRun,
                         int globalNotifications, int courseCount, int courseNotifications, String error,
                         LocalDateTime startedAt, LocalDateTime finishedAt) {
    }

    @Transactional(readOnly = true)
    public List<JobRun> recent(String jobType, int limit) {
        return jdbc.query("""
                SELECT id, job_type, run_date, status, dry_run, global_notifications, course_count,
                       course_notifications, error, started_at, finished_at
                FROM leaderboard_job_runs WHERE job_type = ? ORDER BY run_date DESC, id DESC LIMIT ?
                """, (rs, i) -> new JobRun(rs.getLong("id"), rs.getString("job_type"),
                rs.getDate("run_date").toLocalDate(), rs.getString("status"), rs.getBoolean("dry_run"),
                rs.getInt("global_notifications"), rs.getInt("course_count"), rs.getInt("course_notifications"),
                rs.getString("error"), rs.getTimestamp("started_at").toLocalDateTime(),
                rs.getTimestamp("finished_at") == null ? null : rs.getTimestamp("finished_at").toLocalDateTime()),
                jobType, limit);
    }

    /** A RUNNING row that started before {@code staleBefore} is a crashed run, not a live one. */
    @Transactional(readOnly = true)
    public boolean isRunning(String jobType, LocalDate runDate, LocalDateTime staleBefore) {
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM leaderboard_job_runs
                WHERE job_type = ? AND run_date = ? AND status = 'RUNNING' AND started_at > ?
                """, Integer.class, jobType, runDate, staleBefore);
        return count != null && count > 0;
    }

    @Transactional
    public void finish(String jobType, LocalDate runDate, String status, int globalNotifications, int courseCount,
                       int courseNotifications, String error, LocalDateTime now) {
        jdbc.update("""
                UPDATE leaderboard_job_runs
                SET status = ?, global_notifications = ?, course_count = ?, course_notifications = ?,
                    error = ?, finished_at = ?
                WHERE job_type = ? AND run_date = ?
                """, status, globalNotifications, courseCount, courseNotifications,
                error == null ? null : error.substring(0, Math.min(error.length(), MAX_ERROR_LENGTH)),
                now, jobType, runDate);
    }
}
