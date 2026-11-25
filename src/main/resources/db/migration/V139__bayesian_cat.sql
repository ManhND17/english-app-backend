-- Bayesian adaptive test (adaptive testing v2): IRT difficulty of placement questions on the Elo scale (null = the
-- anchor of the question's CEFR level until calibrated), the model a session was created with (null = staircase),
-- its final per-skill estimates, and the difficulty each answer was scored with so a posterior can be rebuilt.
ALTER TABLE questions
    ADD COLUMN IF NOT EXISTS irt_difficulty     NUMERIC(7, 2),
    ADD COLUMN IF NOT EXISTS irt_response_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS irt_calibrated_at  TIMESTAMP;

ALTER TABLE placement_test_sessions
    ADD COLUMN IF NOT EXISTS model_version   VARCHAR(20),
    ADD COLUMN IF NOT EXISTS skill_estimates JSONB;

ALTER TABLE placement_test_answers
    ADD COLUMN IF NOT EXISTS item_difficulty NUMERIC(7, 2);
