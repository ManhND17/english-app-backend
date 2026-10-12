-- F6: one progress snapshot per student per study day (Asia/Ho_Chi_Minh), rewritten after every learning event.
-- Days without study have no row; the history API carries the previous values forward.
CREATE TABLE learner_progress_snapshots (
    id                BIGSERIAL    PRIMARY KEY,
    student_id        BIGINT       NOT NULL REFERENCES users(id),
    snapshot_date     DATE         NOT NULL,
    cefr_level        VARCHAR(2),
    overall_mastery   NUMERIC(5,2),
    skills            JSONB        NOT NULL DEFAULT '{}'::jsonb,
    measured_seconds  INT          NOT NULL DEFAULT 0,
    estimated_seconds INT          NOT NULL DEFAULT 0,
    activity_count    INT          NOT NULL DEFAULT 0,
    current_streak    INT          NOT NULL DEFAULT 0,
    roadmap_version   INT,
    roadmap_week      INT,
    completed_modules INT,
    total_modules     INT,
    updated_at        TIMESTAMP    NOT NULL,
    CONSTRAINT uk_learner_progress_snapshot UNIQUE (student_id, snapshot_date)
);

CREATE INDEX idx_learner_progress_snapshot_student_date
    ON learner_progress_snapshots (student_id, snapshot_date DESC);
