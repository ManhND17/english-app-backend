-- When a submission got its grade: the teacher dashboard counts gradings per day. Reading, listening and grammar
-- answers are graded on submit; the rest when the teacher saves a score. Earlier grades take the comment time,
-- else the submission time.
ALTER TABLE assignment_submissions ADD COLUMN graded_at timestamp(6) without time zone;

UPDATE assignment_submissions
SET graded_at = COALESCE(commented_at, submitted_at, updated_at)
WHERE status = 'GRADED';

CREATE INDEX idx_assignment_submissions_graded_at ON assignment_submissions (graded_at);
