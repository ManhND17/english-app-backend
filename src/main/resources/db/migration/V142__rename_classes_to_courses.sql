SET LOCAL lock_timeout = '5s';

ALTER TABLE classes RENAME TO courses;
ALTER TABLE class_students RENAME TO course_students;

ALTER SEQUENCE IF EXISTS classes_id_seq RENAME TO courses_id_seq;
ALTER SEQUENCE IF EXISTS class_students_id_seq RENAME TO course_students_id_seq;

ALTER TABLE assignments RENAME COLUMN class_id TO course_id;
ALTER TABLE course_students RENAME COLUMN class_id TO course_id;
ALTER TABLE course_reviews RENAME COLUMN class_id TO course_id;
ALTER TABLE course_weeks RENAME COLUMN class_id TO course_id;
ALTER TABLE enrollment_requests RENAME COLUMN class_id TO course_id;
ALTER TABLE syllabus_items RENAME COLUMN class_id TO course_id;
ALTER TABLE teaching_materials RENAME COLUMN class_id TO course_id;

-- Constraint and index names differ between environments (V1 is a dump, production was baselined),
-- so they are renamed from the catalog instead of by fixed name. Constraints first: renaming a
-- unique or primary key constraint also renames its index.
CREATE FUNCTION pg_temp.course_name(old_name text) RETURNS text
    LANGUAGE sql IMMUTABLE AS $$
    SELECT regexp_replace(
        replace(replace(replace(old_name, 'class_students', 'course_students'), 'classes', 'courses'),
                'class_id', 'course_id'),
        '(^|_)class(_|$)', '\1course\2', 'g')
$$;

DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT conrelid::regclass AS tbl, conname, pg_temp.course_name(conname) AS new_name
        FROM pg_constraint
        WHERE connamespace = current_schema()::regnamespace AND conname ~ 'class'
    LOOP
        IF r.new_name <> r.conname THEN
            EXECUTE format('ALTER TABLE %s RENAME CONSTRAINT %I TO %I', r.tbl, r.conname, r.new_name);
        END IF;
    END LOOP;

    FOR r IN
        SELECT indexname, pg_temp.course_name(indexname) AS new_name
        FROM pg_indexes
        WHERE schemaname = current_schema() AND indexname ~ 'class'
    LOOP
        IF r.new_name <> r.indexname THEN
            EXECUTE format('ALTER INDEX %I RENAME TO %I', r.indexname, r.new_name);
        END IF;
    END LOOP;
END $$;
