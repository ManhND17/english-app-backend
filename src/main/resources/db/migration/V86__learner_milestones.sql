-- F7: durable, immutable achievements derived from learning events.
CREATE TABLE learner_milestones (
    id               BIGSERIAL    PRIMARY KEY,
    student_id       BIGINT       NOT NULL REFERENCES users(id),
    milestone_type   VARCHAR(30)  NOT NULL,
    milestone_key    VARCHAR(200) NOT NULL,
    achieved_at      TIMESTAMP    NOT NULL,
    payload           JSONB        NOT NULL DEFAULT '{}'::jsonb,
    source_event_id  UUID,
    CONSTRAINT uk_learner_milestone UNIQUE (student_id, milestone_type, milestone_key),
    CONSTRAINT ck_learner_milestone_type CHECK (milestone_type IN (
        'STREAK',
        'ACTIVITY_COUNT',
        'SKILL_MASTERY',
        'ROADMAP_MODULE',
        'ROADMAP_WEEK',
        'ROADMAP'
    ))
);

CREATE INDEX idx_learner_milestone_student_achieved
    ON learner_milestones (student_id, achieved_at DESC, id DESC);

