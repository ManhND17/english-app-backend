-- Teacher/admin announcements and assignment reminders: the history of what was sent, to whom and by whom.
-- Each recipient still gets an ordinary notification through notification_outbox.
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'STREAK_REMINDER', 'ASSIGNMENT_DUE', 'NEW_MATERIAL', 'TEACHER_COMMENT', 'SYSTEM', 'ASSIGNMENT', 'GRADE',
    'ANNOUNCEMENT'));

CREATE TABLE announcements (
    id              BIGSERIAL PRIMARY KEY,
    sender_id       BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind            VARCHAR(30)  NOT NULL,
    audience        VARCHAR(30)  NOT NULL,
    course_id       BIGINT       REFERENCES classes(id) ON DELETE SET NULL,
    assignment_id   BIGINT       REFERENCES assignments(id) ON DELETE SET NULL,
    title           VARCHAR(300) NOT NULL,
    body            TEXT         NOT NULL,
    recipient_count INT          NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT ck_announcement_kind CHECK (kind IN ('ANNOUNCEMENT', 'ASSIGNMENT_REMINDER')),
    CONSTRAINT ck_announcement_audience CHECK (audience IN (
        'ALL_STUDENTS', 'ALL_TEACHERS', 'ALL_USERS', 'COURSE', 'SELECTED_STUDENTS')),
    CONSTRAINT ck_announcement_recipient_count CHECK (recipient_count >= 0)
);

CREATE INDEX idx_announcements_sender_created ON announcements (sender_id, created_at DESC);
CREATE INDEX idx_announcements_created ON announcements (created_at DESC);
