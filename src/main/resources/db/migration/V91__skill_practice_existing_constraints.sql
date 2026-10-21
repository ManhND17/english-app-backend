-- Let the today plan suggest skill exercises and teachers assign reading, listening and grammar exercises.

ALTER TABLE today_plan_items DROP CONSTRAINT ck_today_plan_item_type;
ALTER TABLE today_plan_items ADD CONSTRAINT ck_today_plan_item_type CHECK (type IN (
    'VOCABULARY_REVIEW', 'ROADMAP_MODULE', 'PRONUNCIATION',
    'SPEAKING', 'ASSIGNMENT', 'VOCABULARY_TOPIC', 'SKILL_EXERCISE'));

ALTER TABLE assignments DROP CONSTRAINT assignments_module_type_check;
ALTER TABLE assignments ADD CONSTRAINT assignments_module_type_check CHECK (module_type IN (
    'PRONUNCIATION', 'VOCABULARY', 'SPEAKING', 'READING', 'LISTENING', 'GRAMMAR'));
