-- Opt-out chosen by the learner; admins can additionally exclude accounts (cheating, test accounts).
ALTER TABLE users ADD COLUMN leaderboard_visible BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE leaderboard_exclusions (
    user_id     BIGINT       NOT NULL PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    reason      VARCHAR(500) NOT NULL,
    excluded_by BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
