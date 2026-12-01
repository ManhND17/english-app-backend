-- Both columns repeat data reachable through another row: a word round's topic is its word's topic, and a review
-- word's student is its session's student. Rounds from before V82 (no word) lose their topic; they are only read for
-- old assignment submissions, which never look at it.
DROP INDEX IF EXISTS idx_minigame_rounds_student_topic_word;
DROP INDEX IF EXISTS idx_minigame_rounds_student_topic;
ALTER TABLE minigame_rounds DROP COLUMN IF EXISTS topic_id;
CREATE INDEX IF NOT EXISTS idx_minigame_rounds_student_word
    ON minigame_rounds (student_id, vocabulary_id, completed_at);

DROP INDEX IF EXISTS idx_vrw_student_completed;
-- Lookups by student now go through vocabulary_review_sessions (idx_vrs_student_started); uk_vrw_session_word
-- already indexes session_id.
ALTER TABLE vocabulary_review_words DROP COLUMN IF EXISTS student_id;
