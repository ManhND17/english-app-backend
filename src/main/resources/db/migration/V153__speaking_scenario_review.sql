-- Teacher-created system scenarios wait for an admin before learners see them. Existing rows are already live, so
-- they start as APPROVED; learner-created scenarios ignore this column (they are private to their owner).
ALTER TABLE speaking_scenarios
    ADD COLUMN IF NOT EXISTS review_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    ADD COLUMN IF NOT EXISTS review_note VARCHAR(500),
    ADD COLUMN IF NOT EXISTS reviewed_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP;

ALTER TABLE speaking_scenarios DROP CONSTRAINT IF EXISTS chk_speaking_scenarios_review_status;
ALTER TABLE speaking_scenarios
    ADD CONSTRAINT chk_speaking_scenarios_review_status CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED'));

CREATE INDEX IF NOT EXISTS idx_speaking_scenarios_review_status ON speaking_scenarios(review_status);
