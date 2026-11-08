-- V110: Add custom_deadline_at to course_week_activities and support WAITLISTED status in enrollment_requests

-- 1. Add custom_deadline_at to course_week_activities
ALTER TABLE course_week_activities 
ADD COLUMN IF NOT EXISTS custom_deadline_at TIMESTAMP WITH TIME ZONE;

-- 2. Update check constraint on enrollment_requests to allow WAITLISTED
ALTER TABLE enrollment_requests DROP CONSTRAINT IF EXISTS chk_enrollment_requests_status;

ALTER TABLE enrollment_requests ADD CONSTRAINT chk_enrollment_requests_status
    CHECK (status IN ('PENDING', 'WAITLISTED', 'APPROVED', 'REJECTED', 'CANCELLED'));

-- 3. Update active queue index to cover both PENDING and WAITLISTED
DROP INDEX IF EXISTS uq_enrollment_requests_pending;

CREATE UNIQUE INDEX IF NOT EXISTS uq_enrollment_requests_active_queue
    ON enrollment_requests (class_id, student_id)
    WHERE status IN ('PENDING', 'WAITLISTED');

