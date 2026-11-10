-- Course promotion fields for the student "explore courses" catalog (all optional, additive).
ALTER TABLE classes ADD COLUMN IF NOT EXISTS short_description VARCHAR(300);
ALTER TABLE classes ADD COLUMN IF NOT EXISTS thumbnail_url VARCHAR(500);
ALTER TABLE classes ADD COLUMN IF NOT EXISTS is_featured BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE classes ADD COLUMN IF NOT EXISTS featured_order SMALLINT;
