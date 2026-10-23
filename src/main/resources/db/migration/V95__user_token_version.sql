-- Bumped when the password changes (change / reset): tokens carry the version they were issued with, so every
-- access and refresh token issued before the change stops working at once.
ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
