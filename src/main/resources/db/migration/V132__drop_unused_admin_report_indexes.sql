-- The learner and learning report pages were removed; these V130 indexes served only their queries and would cost
-- every write to learning_events, speaking_sessions, roadmap_module_progress and skill_exercise_attempts.
DROP INDEX IF EXISTS idx_learning_events_occurred;
DROP INDEX IF EXISTS idx_speaking_sessions_started;
DROP INDEX IF EXISTS idx_roadmap_module_progress_completed;
DROP INDEX IF EXISTS idx_skill_attempts_exercise_submitted;
