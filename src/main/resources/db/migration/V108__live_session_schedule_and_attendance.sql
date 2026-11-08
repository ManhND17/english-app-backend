-- V108: Live Session Scheduling, Conflict Detection & Attendance Tracking

-- 1. Add datetime, lifecycle status and reschedule reason to course_week_activities
ALTER TABLE course_week_activities
    ADD COLUMN IF NOT EXISTS exact_starts_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS exact_ends_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS live_status VARCHAR(20) DEFAULT 'SCHEDULED',
    ADD COLUMN IF NOT EXISTS reschedule_reason TEXT;

-- Backfill exact_starts_at and exact_ends_at for existing LIVE_SESSION records
-- In PostgreSQL: date + time produces a timestamp, which can then be added with intervals
UPDATE course_week_activities a
SET exact_starts_at = (w.start_date + a.live_starts_at + ((a.day_of_week - 1) * INTERVAL '1 day')),
    exact_ends_at = (w.start_date + a.live_starts_at + ((a.day_of_week - 1) * INTERVAL '1 day') + (COALESCE(a.live_duration_minutes, 60) * INTERVAL '1 minute'))
FROM course_weeks w
WHERE a.week_id = w.id
  AND a.activity_type = 'LIVE_SESSION'
  AND a.live_starts_at IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_cwa_live_time ON course_week_activities(exact_starts_at, exact_ends_at)
    WHERE activity_type = 'LIVE_SESSION';

-- 2. Create course_live_attendances table for tracking attendance and study time
CREATE TABLE IF NOT EXISTS course_live_attendances (
    id BIGSERIAL PRIMARY KEY,
    activity_id BIGINT NOT NULL REFERENCES course_week_activities(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    joined_at TIMESTAMP NOT NULL DEFAULT NOW(),
    status VARCHAR(20) NOT NULL DEFAULT 'ON_TIME',
    study_minutes INT NOT NULL DEFAULT 0,
    note TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP,
    CONSTRAINT uq_activity_student_attendance UNIQUE (activity_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_cla_activity ON course_live_attendances(activity_id);
CREATE INDEX IF NOT EXISTS idx_cla_student ON course_live_attendances(student_id);
