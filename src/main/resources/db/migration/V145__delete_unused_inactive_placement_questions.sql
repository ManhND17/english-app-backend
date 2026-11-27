-- Rows still referenced by a student's test history stay as inactive tombstones: deleting them would break
-- placement_test_answers / sessions / pronunciation claims (no ON DELETE on those FKs) and the reports built on them.
-- Curated listening items waiting for generated audio are inactive by design and must survive.
DELETE FROM questions q
WHERE q.is_active = false
  AND COALESCE(q.content_json->>'publicationStatus', '') <> 'APPROVED_PENDING_AUDIO'
  AND NOT EXISTS (SELECT 1 FROM placement_test_answers a WHERE a.question_id = q.id)
  AND NOT EXISTS (SELECT 1 FROM placement_test_sessions s WHERE s.current_question_id = q.id)
  AND NOT EXISTS (SELECT 1 FROM placement_pronunciation_submissions p WHERE p.question_id = q.id);
