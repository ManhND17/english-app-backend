-- Practice exercises for the skills that only had a placement score so far: reading, listening, grammar.
-- One row per exercise version; a published exercise is never edited in place (a new version replaces it).

CREATE TABLE grammar_points (
    id          SMALLSERIAL  PRIMARY KEY,
    code        VARCHAR(50)  NOT NULL,
    name_vi     VARCHAR(150) NOT NULL,
    name_en     VARCHAR(150) NOT NULL,
    cefr_level  VARCHAR(2)   NOT NULL,
    summary_vi  TEXT,
    sort_order  SMALLINT     NOT NULL DEFAULT 0,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_grammar_point_code UNIQUE (code),
    CONSTRAINT ck_grammar_point_cefr CHECK (cefr_level IN ('A1', 'A2', 'B1', 'B2', 'C1'))
);

CREATE TABLE skill_exercises (
    id                  BIGSERIAL    PRIMARY KEY,
    skill               VARCHAR(10)  NOT NULL,
    cefr_level          VARCHAR(2)   NOT NULL,
    topic_id            SMALLINT,
    grammar_point_id    SMALLINT,
    title               VARCHAR(200) NOT NULL,
    passage             TEXT,
    transcript          TEXT,
    audio_url           VARCHAR(500),
    audio_duration_s    SMALLINT,
    estimated_minutes   SMALLINT     NOT NULL DEFAULT 5,
    status              VARCHAR(10)  NOT NULL DEFAULT 'DRAFT',
    version             SMALLINT     NOT NULL DEFAULT 1,
    previous_version_id BIGINT,
    origin              VARCHAR(10)  NOT NULL,
    created_by          BIGINT,
    published_at        TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL,
    CONSTRAINT fk_skill_exercise_topic FOREIGN KEY (topic_id) REFERENCES topics (id),
    CONSTRAINT fk_skill_exercise_grammar FOREIGN KEY (grammar_point_id) REFERENCES grammar_points (id),
    CONSTRAINT fk_skill_exercise_previous FOREIGN KEY (previous_version_id) REFERENCES skill_exercises (id),
    CONSTRAINT fk_skill_exercise_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_skill_exercise_skill CHECK (skill IN ('READING', 'LISTENING', 'GRAMMAR')),
    CONSTRAINT ck_skill_exercise_cefr CHECK (cefr_level IN ('A1', 'A2', 'B1', 'B2', 'C1')),
    CONSTRAINT ck_skill_exercise_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_skill_exercise_origin CHECK (origin IN ('AI', 'MANUAL')),
    CONSTRAINT ck_skill_exercise_minutes CHECK (estimated_minutes BETWEEN 1 AND 30),
    CONSTRAINT ck_skill_exercise_version CHECK (version >= 1),
    CONSTRAINT ck_skill_exercise_target CHECK (
        (skill IN ('READING', 'LISTENING') AND topic_id IS NOT NULL AND grammar_point_id IS NULL)
        OR (skill = 'GRAMMAR' AND grammar_point_id IS NOT NULL AND topic_id IS NULL)),
    CONSTRAINT ck_skill_exercise_content CHECK (
        (skill IN ('READING', 'GRAMMAR') AND passage IS NOT NULL)
        OR (skill = 'LISTENING' AND transcript IS NOT NULL)),
    CONSTRAINT ck_skill_exercise_published CHECK (
        status <> 'PUBLISHED'
        OR (published_at IS NOT NULL AND (skill <> 'LISTENING' OR audio_url IS NOT NULL)))
);
CREATE INDEX idx_skill_exercises_browse ON skill_exercises (skill, cefr_level, status);
CREATE INDEX idx_skill_exercises_topic ON skill_exercises (topic_id) WHERE topic_id IS NOT NULL;
CREATE INDEX idx_skill_exercises_grammar ON skill_exercises (grammar_point_id) WHERE grammar_point_id IS NOT NULL;
CREATE INDEX idx_skill_exercises_admin ON skill_exercises (status, updated_at DESC);

CREATE TABLE skill_exercise_items (
    id               BIGSERIAL    PRIMARY KEY,
    exercise_id      BIGINT       NOT NULL,
    position         SMALLINT     NOT NULL,
    item_type        VARCHAR(20)  NOT NULL,
    prompt           JSONB        NOT NULL,
    options          JSONB,
    expected_answer  VARCHAR(500) NOT NULL,
    accepted_answers JSONB,
    explanation_vi   TEXT,
    CONSTRAINT fk_skill_item_exercise FOREIGN KEY (exercise_id) REFERENCES skill_exercises (id) ON DELETE CASCADE,
    CONSTRAINT uk_skill_item_position UNIQUE (exercise_id, position),
    CONSTRAINT ck_skill_item_position CHECK (position BETWEEN 1 AND 8),
    CONSTRAINT ck_skill_item_type CHECK (item_type IN (
        'MULTIPLE_CHOICE', 'TRUE_FALSE_NG', 'FILL_BLANK', 'MATCHING', 'ERROR_CORRECTION', 'ORDERING')),
    CONSTRAINT ck_skill_item_accepted CHECK (accepted_answers IS NULL OR jsonb_typeof(accepted_answers) = 'array')
);

CREATE TABLE skill_exercise_attempts (
    id                BIGSERIAL   PRIMARY KEY,
    exercise_id       BIGINT      NOT NULL,
    student_id        BIGINT      NOT NULL,
    attempt_no        SMALLINT    NOT NULL,
    status            VARCHAR(12) NOT NULL DEFAULT 'IN_PROGRESS',
    started_at        TIMESTAMP   NOT NULL,
    submitted_at      TIMESTAMP,
    duration_seconds  INTEGER,
    listen_count      SMALLINT,
    correct_count     SMALLINT,
    total_count       SMALLINT,
    score             SMALLINT,
    repeat_within_24h BOOLEAN     NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_skill_attempt_exercise FOREIGN KEY (exercise_id) REFERENCES skill_exercises (id),
    CONSTRAINT fk_skill_attempt_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT ck_skill_attempt_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED')),
    CONSTRAINT ck_skill_attempt_no CHECK (attempt_no >= 1),
    CONSTRAINT ck_skill_attempt_score CHECK (score IS NULL OR score BETWEEN 0 AND 100),
    CONSTRAINT ck_skill_attempt_counts CHECK (
        correct_count IS NULL OR (correct_count >= 0 AND total_count > 0 AND correct_count <= total_count)),
    CONSTRAINT ck_skill_attempt_duration CHECK (duration_seconds IS NULL OR duration_seconds BETWEEN 0 AND 1800),
    CONSTRAINT ck_skill_attempt_listen CHECK (listen_count IS NULL OR listen_count >= 0),
    CONSTRAINT ck_skill_attempt_submitted CHECK (
        status <> 'SUBMITTED'
        OR (submitted_at IS NOT NULL AND score IS NOT NULL AND correct_count IS NOT NULL AND total_count IS NOT NULL))
);
CREATE UNIQUE INDEX uk_skill_attempt_open
    ON skill_exercise_attempts (exercise_id, student_id) WHERE status = 'IN_PROGRESS';
CREATE INDEX idx_skill_attempts_student
    ON skill_exercise_attempts (student_id, submitted_at DESC) WHERE status = 'SUBMITTED';
CREATE INDEX idx_skill_attempts_student_exercise
    ON skill_exercise_attempts (student_id, exercise_id, submitted_at DESC);
CREATE INDEX idx_skill_attempts_open_started
    ON skill_exercise_attempts (started_at) WHERE status = 'IN_PROGRESS';

CREATE TABLE skill_exercise_attempt_answers (
    attempt_id BIGINT       NOT NULL,
    item_id    BIGINT       NOT NULL,
    answer     VARCHAR(500),
    is_correct BOOLEAN      NOT NULL,
    CONSTRAINT pk_skill_attempt_answer PRIMARY KEY (attempt_id, item_id),
    CONSTRAINT fk_skill_answer_attempt FOREIGN KEY (attempt_id) REFERENCES skill_exercise_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_skill_answer_item FOREIGN KEY (item_id) REFERENCES skill_exercise_items (id)
);
CREATE INDEX idx_skill_answers_item ON skill_exercise_attempt_answers (item_id) WHERE is_correct = FALSE;
