-- Learner-created (private) speaking scenarios.
-- owner_id NULL = system scenario (library, roadmap, assignments); otherwise only the owner can use it.

-- SMALLINT ids run out at 32767 once learners create scenarios.
ALTER TABLE speaking_scenarios ALTER COLUMN id TYPE INTEGER;
ALTER TABLE speaking_sessions ALTER COLUMN scenario_id TYPE INTEGER;
ALTER TABLE speaking_start_requests ALTER COLUMN scenario_id TYPE INTEGER;

ALTER TABLE speaking_scenarios
    ADD COLUMN owner_id   BIGINT REFERENCES users(id),
    ADD COLUMN deleted_at TIMESTAMP,
    ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT now(),
    ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT now();

CREATE INDEX IF NOT EXISTS idx_speaking_scenarios_owner
    ON speaking_scenarios (owner_id, created_at DESC)
    WHERE owner_id IS NOT NULL AND deleted_at IS NULL;
