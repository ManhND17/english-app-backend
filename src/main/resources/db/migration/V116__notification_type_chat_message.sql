-- Chat (V112) introduced NotificationType.CHAT_MESSAGE, but the type check was last rebuilt in V115 without it.
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'STREAK_REMINDER', 'ASSIGNMENT_DUE', 'NEW_MATERIAL', 'TEACHER_COMMENT', 'SYSTEM', 'ASSIGNMENT', 'GRADE',
    'ANNOUNCEMENT', 'LEADERBOARD_GLOBAL', 'LEADERBOARD_COURSE', 'LEAGUE_RESULT', 'CHAT_MESSAGE'));
