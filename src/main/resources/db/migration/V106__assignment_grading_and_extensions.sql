-- ============================================================================
-- V106: Assignment Grading Overrides & Personal Extensions (Phase 3)
-- ============================================================================

-- 1. Extend assignment_submissions with auto-grading, teacher override tracking, and late flag
ALTER TABLE assignment_submissions
    ADD COLUMN IF NOT EXISTS auto_score NUMERIC(5,2),
    ADD COLUMN IF NOT EXISTS score_overridden_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS score_overridden_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS late BOOLEAN NOT NULL DEFAULT FALSE;

-- Backfill auto_score from existing score for historic records
UPDATE assignment_submissions
SET auto_score = score
WHERE auto_score IS NULL AND score IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_assignment_submissions_late
    ON assignment_submissions (assignment_id, late);

-- 2. Personal assignment extensions
CREATE TABLE IF NOT EXISTS assignment_extensions (
    id BIGSERIAL PRIMARY KEY,
    assignment_id BIGINT NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    requested_deadline TIMESTAMP WITH TIME ZONE NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'REQUESTED',
    decided_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    decided_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_assignment_extensions_status
        CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED')),
    CONSTRAINT uq_assignment_extensions_assignment_student
        UNIQUE (assignment_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_assignment_extensions_student_status
    ON assignment_extensions (student_id, status);

CREATE INDEX IF NOT EXISTS idx_assignment_extensions_assignment_status
    ON assignment_extensions (assignment_id, status);

CREATE INDEX IF NOT EXISTS idx_assignment_extensions_status_created
    ON assignment_extensions (status, created_at);

