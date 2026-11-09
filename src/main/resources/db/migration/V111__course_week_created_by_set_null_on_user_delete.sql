ALTER TABLE course_weeks
    DROP CONSTRAINT IF EXISTS course_weeks_created_by_fkey,
    ADD CONSTRAINT course_weeks_created_by_fkey
        FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE course_week_activities
    DROP CONSTRAINT IF EXISTS course_week_activities_created_by_fkey,
    ADD CONSTRAINT course_week_activities_created_by_fkey
        FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;

