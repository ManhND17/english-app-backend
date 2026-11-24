-- Admin learning outcomes: activity, attempts, sessions and roadmap modules over a date range across all learners.
CREATE INDEX IF NOT EXISTS idx_learning_events_occurred ON learning_events (occurred_at);
CREATE INDEX IF NOT EXISTS idx_skill_attempts_submitted
    ON skill_exercise_attempts (submitted_at) WHERE status = 'SUBMITTED';
CREATE INDEX IF NOT EXISTS idx_skill_attempts_exercise_submitted
    ON skill_exercise_attempts (exercise_id) WHERE status = 'SUBMITTED';
CREATE INDEX IF NOT EXISTS idx_speaking_sessions_started ON speaking_sessions (started_at);
CREATE INDEX IF NOT EXISTS idx_roadmap_module_progress_completed
    ON roadmap_module_progress (completed_at) WHERE completed_at IS NOT NULL;
