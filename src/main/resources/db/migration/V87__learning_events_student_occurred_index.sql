-- A student's activities of one day (teacher student page: GET /teacher/students/{id}/activities).
CREATE INDEX IF NOT EXISTS idx_learning_events_student_occurred
    ON public.learning_events (student_id, occurred_at);
