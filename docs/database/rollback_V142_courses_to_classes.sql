-- Manual rollback of V142. Not a Flyway migration: run it by hand, then delete the V142 row:
--   DELETE FROM flyway_schema_history WHERE version = '142';
-- and only then deploy the jar from before the rename.
BEGIN;
SET LOCAL lock_timeout = '5s';

ALTER INDEX idx_course_reviews_course_period RENAME TO idx_course_reviews_class_period;
ALTER INDEX idx_course_weeks_course RENAME TO idx_course_weeks_class;
ALTER INDEX idx_enrollment_requests_course_status RENAME TO idx_enrollment_requests_class_status;

ALTER TABLE courses RENAME CONSTRAINT chk_courses_required_plan TO chk_classes_required_plan;
ALTER TABLE courses RENAME CONSTRAINT courses_cefr_target_check TO classes_cefr_target_check;
ALTER TABLE courses RENAME CONSTRAINT courses_pkey TO classes_pkey;
ALTER TABLE course_students RENAME CONSTRAINT course_students_pkey TO class_students_pkey;
ALTER TABLE course_students RENAME CONSTRAINT course_students_status_check TO class_students_status_check;
ALTER TABLE course_students RENAME CONSTRAINT uk_course_students_course_id_student_id TO uk_class_students_class_id_student_id;
ALTER TABLE course_reviews RENAME CONSTRAINT course_reviews_course_id_fkey TO course_reviews_class_id_fkey;
ALTER TABLE course_weeks RENAME CONSTRAINT course_weeks_course_id_fkey TO course_weeks_class_id_fkey;
ALTER TABLE course_weeks RENAME CONSTRAINT uq_course_weeks_course_week TO uq_course_weeks_class_week;
ALTER TABLE enrollment_requests RENAME CONSTRAINT enrollment_requests_course_id_fkey TO enrollment_requests_class_id_fkey;

ALTER TABLE assignments RENAME COLUMN course_id TO class_id;
ALTER TABLE course_students RENAME COLUMN course_id TO class_id;
ALTER TABLE course_reviews RENAME COLUMN course_id TO class_id;
ALTER TABLE course_weeks RENAME COLUMN course_id TO class_id;
ALTER TABLE enrollment_requests RENAME COLUMN course_id TO class_id;
ALTER TABLE syllabus_items RENAME COLUMN course_id TO class_id;
ALTER TABLE teaching_materials RENAME COLUMN course_id TO class_id;

ALTER SEQUENCE IF EXISTS courses_id_seq RENAME TO classes_id_seq;
ALTER SEQUENCE IF EXISTS course_students_id_seq RENAME TO class_students_id_seq;

ALTER TABLE course_students RENAME TO class_students;
ALTER TABLE courses RENAME TO classes;
COMMIT;
