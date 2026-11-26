-- A conversation about a course material keeps the material's title. When the material is deleted, document_id
-- becomes NULL (fk_ai_conversation_document) and the conversation shows as "document removed" instead of quietly
-- turning into a free conversation.
ALTER TABLE ai_conversation ADD COLUMN IF NOT EXISTS document_title VARCHAR(300);

UPDATE ai_conversation c
SET document_title = d.title
FROM kb_document d
WHERE d.id = c.document_id AND c.document_title IS NULL;

-- AI tutor questions a day for a student on the plan; NULL = unlimited (the default for every plan).
ALTER TABLE subscription_plans ADD COLUMN IF NOT EXISTS tutor_daily_limit INT;
ALTER TABLE subscription_plans DROP CONSTRAINT IF EXISTS ck_subscription_plans_tutor_daily_limit;
ALTER TABLE subscription_plans
    ADD CONSTRAINT ck_subscription_plans_tutor_daily_limit CHECK (tutor_daily_limit IS NULL OR tutor_daily_limit >= 0);

-- The stale-answer job looks for STREAMING answers every minute.
CREATE INDEX IF NOT EXISTS idx_ai_message_streaming ON ai_message (updated_at) WHERE status = 'STREAMING';
