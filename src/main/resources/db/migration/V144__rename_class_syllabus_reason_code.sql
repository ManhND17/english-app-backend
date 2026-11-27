-- today_plan_items.reason_code stores the enum name that the API returns as reasonCode.
UPDATE today_plan_items SET reason_code = 'COURSE_SYLLABUS' WHERE reason_code = 'CLASS_SYLLABUS';
