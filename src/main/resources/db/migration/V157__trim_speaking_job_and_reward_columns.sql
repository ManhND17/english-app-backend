-- Columns and a table the app only ever wrote:
-- * speaking_job_attempts logged every worker attempt but nothing read it; speaking_jobs keeps the attempt count.
-- * speaking_jobs error/timing columns were never read; the learner-facing error is speaking_turns.error_code.
-- * speaking_reward_ledger only guards "XP once per session" through its session_id key: the amount is
--   speaking_sessions.xp_earned and the student is the session's student.
DROP TABLE IF EXISTS speaking_job_attempts;
ALTER TABLE speaking_jobs
    DROP COLUMN IF EXISTS error_code,
    DROP COLUMN IF EXISTS error_message,
    DROP COLUMN IF EXISTS started_at,
    DROP COLUMN IF EXISTS finished_at;
ALTER TABLE speaking_reward_ledger
    DROP COLUMN IF EXISTS xp_amount,
    DROP COLUMN IF EXISTS student_id;
