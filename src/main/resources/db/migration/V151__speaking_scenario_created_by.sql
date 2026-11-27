-- Teacher who created a system scenario: teachers may only edit or toggle their own. Existing rows stay NULL and
-- are treated as admin-owned, so only admins can change them.
ALTER TABLE speaking_scenarios
    ADD COLUMN IF NOT EXISTS created_by BIGINT REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_speaking_scenarios_created_by ON speaking_scenarios(created_by);
