-- An answer's session is its review word's session, so the column only repeated it. Answers of a session are now
-- found through vocabulary_review_words (uk_vrw_session_word) and idx_vra_review_word.
DROP INDEX IF EXISTS idx_vra_session_position;
ALTER TABLE vocabulary_review_answers DROP COLUMN IF EXISTS session_id;
