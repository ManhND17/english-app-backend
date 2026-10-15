-- Mini-game rounds move from "one topic, one game type" to "one word, four questions" (docs/module_4).

-- Old-style rounds still in progress can no longer be played (the old API is removed): detach and delete them.
UPDATE minigame_results SET round_id = NULL
WHERE round_id IN (SELECT id FROM minigame_rounds WHERE status = 'IN_PROGRESS');
DELETE FROM minigame_rounds WHERE status = 'IN_PROGRESS';

-- The game type now belongs to each question (minigame_round_questions); old rounds keep theirs in minigame_results.
ALTER TABLE minigame_rounds DROP CONSTRAINT chk_minigame_rounds_game_type;
ALTER TABLE minigame_rounds DROP COLUMN game_type;

-- New rounds always have a word; completed old rounds keep NULL and are only read for old assignment submissions.
ALTER TABLE minigame_rounds ADD COLUMN vocabulary_id BIGINT REFERENCES vocabulary(id);

-- Word status and progress: a student's rounds by topic, word and completion time.
CREATE INDEX idx_minigame_rounds_student_topic_word
    ON minigame_rounds (student_id, topic_id, vocabulary_id, completed_at);

-- At most one open round per word and student, so two devices cannot start the same word twice.
CREATE UNIQUE INDEX uk_minigame_rounds_open_word
    ON minigame_rounds (student_id, vocabulary_id) WHERE status = 'IN_PROGRESS';
