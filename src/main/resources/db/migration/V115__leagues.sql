ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'STREAK_REMINDER', 'ASSIGNMENT_DUE', 'NEW_MATERIAL', 'TEACHER_COMMENT', 'SYSTEM', 'ASSIGNMENT', 'GRADE',
    'ANNOUNCEMENT', 'LEADERBOARD_GLOBAL', 'LEADERBOARD_COURSE', 'LEAGUE_RESULT'));

-- Weekly leagues. tier is 1 (Bronze) to 5 (Diamond). Weekly XP is not stored: it is summed from
-- student_daily_activity over the cohort's week, and frozen into league_members when the week is settled.
CREATE TABLE league_user_tiers (
    user_id    BIGINT    NOT NULL PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    tier       SMALLINT  NOT NULL CHECK (tier BETWEEN 1 AND 5),
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE league_cohorts (
    id         BIGSERIAL PRIMARY KEY,
    week_start DATE        NOT NULL,
    tier       SMALLINT    NOT NULL CHECK (tier BETWEEN 1 AND 5),
    status     VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'FINALIZED')),
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_league_cohorts_week_tier ON league_cohorts (week_start, tier);
CREATE INDEX idx_league_cohorts_active ON league_cohorts (week_start) WHERE status = 'ACTIVE';

CREATE TABLE league_members (
    cohort_id  BIGINT      NOT NULL REFERENCES league_cohorts (id) ON DELETE CASCADE,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    week_start DATE        NOT NULL,
    tier       SMALLINT    NOT NULL CHECK (tier BETWEEN 1 AND 5),
    final_rank INTEGER,
    final_xp   BIGINT,
    outcome    VARCHAR(10) CHECK (outcome IN ('PROMOTED', 'DEMOTED', 'STAY')),
    PRIMARY KEY (cohort_id, user_id),
    CONSTRAINT uk_league_member_week UNIQUE (week_start, user_id)
);
CREATE INDEX idx_league_members_user ON league_members (user_id, week_start DESC);
