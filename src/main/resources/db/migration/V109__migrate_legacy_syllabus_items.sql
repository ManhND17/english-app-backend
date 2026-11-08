-- V109: Migrate legacy syllabus_items into course_weeks & course_week_activities

-- 1. Create course_weeks for distinct (class_id, week_number) from syllabus_items where no course_week exists yet
INSERT INTO course_weeks (class_id, week_number, start_date, title, goal, status, created_by, created_at, updated_at)
SELECT 
    s.class_id,
    s.week_number,
    COALESCE(
        MIN(s.scheduled_date),
        c.start_date + ((s.week_number - 1) * INTERVAL '7 days'),
        CURRENT_DATE
    )::date AS start_date,
    'Tuần ' || s.week_number AS title,
    'Lộ trình được chuyển đổi tự động từ dữ liệu cũ' AS goal,
    'DRAFT' AS status,
    s.created_by,
    NOW(),
    NOW()
FROM syllabus_items s
JOIN classes c ON s.class_id = c.id
WHERE NOT EXISTS (
    SELECT 1 FROM course_weeks w 
    WHERE w.class_id = s.class_id AND w.week_number = s.week_number
)
GROUP BY s.class_id, s.week_number, c.start_date, s.created_by
ON CONFLICT (class_id, week_number) DO NOTHING;

-- 2. Create course_week_activities for each syllabus_item mapping to Monday (day_of_week = 1)
INSERT INTO course_week_activities (
    week_id, day_of_week, activity_type, ref_id, title, note, sort_order, created_by, created_at, updated_at
)
SELECT 
    w.id AS week_id,
    1 AS day_of_week,
    CASE WHEN s.material_id IS NOT NULL THEN 'MATERIAL' ELSE 'VOCABULARY' END AS activity_type,
    s.material_id AS ref_id,
    s.title,
    s.description AS note,
    s.sort_order,
    s.created_by,
    NOW(),
    NOW()
FROM syllabus_items s
JOIN course_weeks w ON w.class_id = s.class_id AND w.week_number = s.week_number
WHERE NOT EXISTS (
    SELECT 1 FROM course_week_activities a 
    WHERE a.week_id = w.id AND a.title = s.title
);
