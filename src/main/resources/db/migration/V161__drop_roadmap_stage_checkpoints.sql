-- The end-of-stage quiz is withdrawn: stages unlock when the previous one is done, the final test assesses the roadmap.
DELETE FROM public.today_plan_items WHERE type = 'ROADMAP_CHECKPOINT';

ALTER TABLE public.today_plan_items DROP CONSTRAINT IF EXISTS ck_today_plan_item_type;
ALTER TABLE public.today_plan_items ADD CONSTRAINT ck_today_plan_item_type CHECK (type IN (
    'VOCABULARY_REVIEW', 'ROADMAP_MODULE', 'PRONUNCIATION', 'SPEAKING', 'ASSIGNMENT', 'VOCABULARY_TOPIC',
    'SKILL_EXERCISE'));

DROP TABLE IF EXISTS public.roadmap_stage_checkpoints;
