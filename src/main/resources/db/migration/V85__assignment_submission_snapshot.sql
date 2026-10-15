-- Result of a vocabulary submission, frozen when submitted (per word: latest round score, attempts, wrong games).
ALTER TABLE assignment_submissions ADD COLUMN result_snapshot JSONB;
