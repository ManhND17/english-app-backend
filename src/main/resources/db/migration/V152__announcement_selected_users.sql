-- Admins can announce to hand-picked users (one or a group), not only to a role or a course.
ALTER TABLE announcements DROP CONSTRAINT IF EXISTS ck_announcement_audience;
ALTER TABLE announcements ADD CONSTRAINT ck_announcement_audience CHECK (audience IN (
    'ALL_STUDENTS', 'ALL_TEACHERS', 'ALL_USERS', 'COURSE', 'SELECTED_STUDENTS', 'SELECTED_USERS'));
