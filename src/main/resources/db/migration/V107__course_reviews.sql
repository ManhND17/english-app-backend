-- V107: Course Reviews for Pro Max classes (weekly, 4-week block, final course review)
CREATE TABLE IF NOT EXISTS course_reviews (
    id BIGSERIAL PRIMARY KEY,
    class_id BIGINT NOT NULL REFERENCES classes(id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    period_type VARCHAR(10) NOT NULL,
    period_index SMALLINT NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    due_at TIMESTAMP NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    overall_rating SMALLINT,
    skill_ratings JSONB,
    comment_text TEXT,
    comment_audio_url VARCHAR(500),
    stats_snapshot JSONB,
    ai_draft BOOLEAN NOT NULL DEFAULT FALSE,
    reviewer_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    published_at TIMESTAMP,
    overdue_notified_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_course_reviews_period UNIQUE (class_id, student_id, period_type, period_index),
    CONSTRAINT chk_course_reviews_period_type CHECK (period_type IN ('WEEK', 'BLOCK', 'FINAL')),
    CONSTRAINT chk_course_reviews_status CHECK (status IN ('PENDING', 'DRAFT', 'PUBLISHED')),
    CONSTRAINT chk_course_reviews_rating CHECK (overall_rating IS NULL OR (overall_rating >= 1 AND overall_rating <= 5))
);

CREATE INDEX IF NOT EXISTS idx_course_reviews_class_period ON course_reviews(class_id, period_type, period_index);
CREATE INDEX IF NOT EXISTS idx_course_reviews_status_due ON course_reviews(status, due_at);
CREATE INDEX IF NOT EXISTS idx_course_reviews_student ON course_reviews(student_id, status);
CREATE INDEX IF NOT EXISTS idx_course_reviews_reviewer ON course_reviews(reviewer_id, status);
