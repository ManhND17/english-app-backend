-- Per-day XP lives next to per-day study time so weekly/monthly leaderboards are a plain SUM over a date range.
-- No backfill: xp_transactions was never written by the app, so earlier daily XP cannot be reconstructed.
ALTER TABLE student_daily_activity ADD COLUMN xp_earned INTEGER NOT NULL DEFAULT 0;

CREATE INDEX idx_student_daily_activity_date_student
    ON student_daily_activity (activity_date, student_id);

-- Standard ShedLock table: guarantees a @Scheduled job runs on one instance at a time.
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
