-- ============================================================
-- V99: Kiểm tra cuối khóa (docs/final_assessment)
--   1. placement_test_sessions dùng chung cho bài đầu vào và bài cuối khóa (cột purpose)
--   2. course_assessments: một báo cáo cho mỗi phiên bản lộ trình
--   3. roadmap_generation_jobs: mục tiêu CEFR và CEFR từng kỹ năng cho lộ trình sau bài cuối khóa
-- ============================================================

-- 1. Phiên làm bài theo loại bài
ALTER TABLE placement_test_sessions
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'PLACEMENT',
    ADD COLUMN roadmap_version INT;

ALTER TABLE placement_test_sessions
    ADD CONSTRAINT chk_placement_sessions_purpose CHECK (purpose IN ('PLACEMENT', 'FINAL')),
    ADD CONSTRAINT chk_placement_sessions_final_version CHECK (purpose = 'PLACEMENT' OR roadmap_version IS NOT NULL);

-- Một phiên đang làm cho mỗi học viên và mỗi loại bài (thay index cũ chỉ theo học viên, V22).
DROP INDEX IF EXISTS uidx_placement_sessions_one_active_per_student;
CREATE UNIQUE INDEX uidx_placement_sessions_one_active_per_purpose
    ON placement_test_sessions (student_id, purpose)
    WHERE is_completed = false;

-- Chọn câu tránh lặp theo học viên: tra các lượt đã trả lời một câu.
CREATE INDEX IF NOT EXISTS idx_placement_answers_question
    ON placement_test_answers (question_id, session_id);

-- 2. Báo cáo cuối khóa
CREATE TABLE course_assessments (
    id                   BIGSERIAL PRIMARY KEY,
    student_id           BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    roadmap_version      INT         NOT NULL,
    session_id           BIGINT      REFERENCES placement_test_sessions(id) ON DELETE SET NULL,
    status               VARCHAR(20) NOT NULL,
    skipped              BOOLEAN     NOT NULL DEFAULT FALSE,
    placement_skipped    BOOLEAN     NOT NULL DEFAULT FALSE,
    cefr_before          VARCHAR(2),
    cefr_after           VARCHAR(2)  NOT NULL,
    skills               JSONB       NOT NULL,
    feedback             JSONB,
    feedback_source      VARCHAR(20),
    feedback_attempts    SMALLINT    NOT NULL DEFAULT 0,
    recommendation       JSONB       NOT NULL,
    next_roadmap_version INT,
    completed_at         TIMESTAMP   NOT NULL,
    created_at           TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_course_assessment_version UNIQUE (student_id, roadmap_version),
    CONSTRAINT chk_course_assessment_status CHECK (status IN ('PENDING', 'READY')),
    CONSTRAINT chk_course_assessment_source CHECK (feedback_source IS NULL OR feedback_source IN ('AI', 'TEMPLATE'))
);

CREATE INDEX idx_course_assessments_student_created ON course_assessments (student_id, created_at DESC);
CREATE INDEX idx_course_assessments_pending ON course_assessments (updated_at) WHERE status = 'PENDING';

-- 3. Lộ trình tiếp theo: NULL = như cũ (mục tiêu = bậc hiện tại + 1, mọi module theo CEFR tổng)
ALTER TABLE roadmap_generation_jobs
    ADD COLUMN target_cefr  VARCHAR(2),
    ADD COLUMN skill_levels JSONB;
