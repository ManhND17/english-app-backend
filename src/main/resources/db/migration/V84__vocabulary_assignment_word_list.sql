-- Vocabulary assignments keep the word list fixed when given; hidden words are skipped when the student plays.
ALTER TABLE assignments ADD COLUMN vocabulary_ids JSONB;
-- When the assignment was given (or its topic changed): only rounds completed after it count.
ALTER TABLE assignments ADD COLUMN content_updated_at TIMESTAMP;
UPDATE assignments SET content_updated_at = created_at;
ALTER TABLE assignments ALTER COLUMN content_updated_at SET NOT NULL;

-- Existing vocabulary assignments move to the new flow with the topic's published words.
UPDATE assignments a SET vocabulary_ids = (
    SELECT COALESCE(jsonb_agg(v.id ORDER BY v.id), '[]'::jsonb)
    FROM vocabulary v WHERE v.topic_id = a.ref_id AND v.status = 'PUBLISHED')
WHERE a.module_type = 'VOCABULARY';
