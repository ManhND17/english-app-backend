-- Accounts created by the demo data seeder. A reseed removes exactly these users (and what they own), never an
-- account picked by e-mail pattern, so simulated users can carry realistic addresses next to real ones.
-- The row goes away with the user, whoever deletes it.
CREATE TABLE IF NOT EXISTS demo_seed_accounts (
    user_id    BIGINT      PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    kind       VARCHAR(20) NOT NULL,
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_demo_seed_accounts_kind CHECK (kind IN ('PERSONA', 'LEARNER', 'TEACHER'))
);
