-- ============================================================================
-- V105: Enrollment Requests (Phase 2 - Weekly Course Management)
-- ============================================================================

CREATE TABLE IF NOT EXISTS enrollment_requests (
    id BIGSERIAL PRIMARY KEY,
    class_id BIGINT NOT NULL REFERENCES classes(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    message VARCHAR(500),
    decision_note VARCHAR(500),
    decided_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_enrollment_requests_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'))
);

-- A student can have at most one PENDING enrollment request per course.
CREATE UNIQUE INDEX IF NOT EXISTS uq_enrollment_requests_pending
    ON enrollment_requests (class_id, student_id)
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_enrollment_requests_class_status
    ON enrollment_requests (class_id, status, created_at);

CREATE INDEX IF NOT EXISTS idx_enrollment_requests_student_status
    ON enrollment_requests (student_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_enrollment_requests_status_created
    ON enrollment_requests (status, created_at);

