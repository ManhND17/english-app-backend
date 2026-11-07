-- Who added a roadmap lesson: the course's teacher may change only the lessons they added; admins change any.
-- Lessons added before this column are treated as the admin's (NULL), so teachers cannot change them.
ALTER TABLE syllabus_items ADD COLUMN IF NOT EXISTS created_by bigint REFERENCES users(id) ON DELETE SET NULL;
