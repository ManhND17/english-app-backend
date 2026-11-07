-- ============================================================================
-- V104: Course Management - Weekly Course, Two Content Scopes, and Assignments
-- ============================================================================

-- 1. Upgrade classes table
UPDATE classes SET required_plan = 'PREMIUM' WHERE required_plan = 'BASIC';

ALTER TABLE classes
    ADD COLUMN IF NOT EXISTS max_students SMALLINT DEFAULT 30 NOT NULL,
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'DRAFT' NOT NULL,
    ADD COLUMN IF NOT EXISTS enrollment_open_at DATE,
    ADD COLUMN IF NOT EXISTS enrollment_close_at DATE;

-- Existing classes get the status their dates give (CourseLifecycleService keeps it up to date afterwards).
UPDATE classes SET status = CASE
        WHEN end_date IS NOT NULL AND end_date < CURRENT_DATE THEN 'ENDED'
        WHEN start_date IS NULL OR start_date <= CURRENT_DATE THEN 'IN_PROGRESS'
        ELSE 'ENROLLING'
    END
WHERE status = 'DRAFT';

-- 2. Two Content Scopes (content_scope: 'SYSTEM' vs 'COURSE')
ALTER TABLE topics
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

ALTER TABLE grammar_points
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

ALTER TABLE skill_exercises
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

ALTER TABLE speaking_scenarios
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

ALTER TABLE ipa_example_words
    ADD COLUMN IF NOT EXISTS content_scope VARCHAR(20) DEFAULT 'SYSTEM' NOT NULL;

CREATE INDEX IF NOT EXISTS idx_topics_scope ON topics(content_scope);
CREATE INDEX IF NOT EXISTS idx_grammar_points_scope ON grammar_points(content_scope);
CREATE INDEX IF NOT EXISTS idx_skill_exercises_scope ON skill_exercises(content_scope);
CREATE INDEX IF NOT EXISTS idx_speaking_scenarios_scope ON speaking_scenarios(content_scope);
CREATE INDEX IF NOT EXISTS idx_ipa_example_words_scope ON ipa_example_words(content_scope);

-- 3. Course Weeks (Lộ trình tuần)
CREATE TABLE IF NOT EXISTS course_weeks (
    id BIGSERIAL PRIMARY KEY,
    class_id BIGINT NOT NULL REFERENCES classes(id) ON DELETE CASCADE,
    week_number SMALLINT NOT NULL,
    start_date DATE NOT NULL,
    title VARCHAR(200) NOT NULL,
    goal TEXT,
    status VARCHAR(20) DEFAULT 'DRAFT' NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uq_course_weeks_class_week UNIQUE (class_id, week_number)
);

CREATE INDEX IF NOT EXISTS idx_course_weeks_class ON course_weeks(class_id);

-- 4. Course Week Activities (Hoạt động ngày trong tuần)
CREATE TABLE IF NOT EXISTS course_week_activities (
    id BIGSERIAL PRIMARY KEY,
    week_id BIGINT NOT NULL REFERENCES course_weeks(id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL, -- 1: Mon, ..., 7: Sun
    activity_type VARCHAR(20) NOT NULL, -- VOCABULARY, GRAMMAR, SPEAKING, PRONUNCIATION, READING, LISTENING, MATERIAL, LIVE_SESSION
    ref_id BIGINT,
    vocabulary_ids JSONB,
    grammar_point_id BIGINT REFERENCES grammar_points(id),
    material_ids JSONB,
    title VARCHAR(200) NOT NULL,
    note TEXT,
    live_starts_at TIME,
    live_duration_minutes SMALLINT,
    live_meeting_url VARCHAR(500),
    live_recording_url VARCHAR(500),
    sort_order SMALLINT DEFAULT 0 NOT NULL,
    assignment_id BIGINT REFERENCES assignments(id) ON DELETE SET NULL,
    created_by BIGINT REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_course_week_activities_week ON course_week_activities(week_id, day_of_week);

-- 5. Upgrade assignments table
ALTER TABLE assignments
    ADD COLUMN IF NOT EXISTS available_from TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS week_activity_id BIGINT UNIQUE REFERENCES course_week_activities(id) ON DELETE SET NULL;

