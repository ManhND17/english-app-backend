ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'STREAK_REMINDER', 'ASSIGNMENT_DUE', 'NEW_MATERIAL', 'TEACHER_COMMENT', 'SYSTEM', 'ASSIGNMENT', 'GRADE',
    'ANNOUNCEMENT', 'LEADERBOARD_GLOBAL', 'LEADERBOARD_COURSE'));

ALTER TABLE users ADD COLUMN leaderboard_notifications BOOLEAN NOT NULL DEFAULT TRUE;

-- Standings as of each daily job run: tomorrow's job compares against them to tell who moved up or down.
CREATE TABLE leaderboard_snapshots (
    id            BIGSERIAL PRIMARY KEY,
    scope         VARCHAR(10) NOT NULL,
    course_id     BIGINT      REFERENCES classes (id) ON DELETE CASCADE,
    metric        VARCHAR(20) NOT NULL,
    period        VARCHAR(10) NOT NULL,
    snapshot_date DATE        NOT NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_leaderboard_snapshot_scope CHECK (
        (scope = 'GLOBAL' AND course_id IS NULL) OR (scope = 'COURSE' AND course_id IS NOT NULL))
);
CREATE UNIQUE INDEX uk_leaderboard_snapshot
    ON leaderboard_snapshots (scope, COALESCE(course_id, 0), metric, period, snapshot_date);

CREATE TABLE leaderboard_snapshot_entries (
    snapshot_id BIGINT  NOT NULL REFERENCES leaderboard_snapshots (id) ON DELETE CASCADE,
    user_id     BIGINT  NOT NULL,
    rank        INTEGER NOT NULL,
    score       BIGINT  NOT NULL,
    PRIMARY KEY (snapshot_id, user_id)
);

CREATE TABLE leaderboard_job_runs (
    id                     BIGSERIAL PRIMARY KEY,
    job_type               VARCHAR(40) NOT NULL,
    run_date               DATE        NOT NULL,
    status                 VARCHAR(10) NOT NULL,
    dry_run                BOOLEAN     NOT NULL DEFAULT FALSE,
    global_notifications   INTEGER     NOT NULL DEFAULT 0,
    course_count           INTEGER     NOT NULL DEFAULT 0,
    course_notifications   INTEGER     NOT NULL DEFAULT 0,
    error                  VARCHAR(500),
    started_at             TIMESTAMP   NOT NULL,
    finished_at            TIMESTAMP,
    CONSTRAINT uk_leaderboard_job_run UNIQUE (job_type, run_date)
);
