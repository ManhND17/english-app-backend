-- The four questions of a word round. The backend builds and grades them; expected_answer is never sent to the app.
CREATE TABLE minigame_round_questions (
    id              BIGSERIAL PRIMARY KEY,
    round_id        BIGINT       NOT NULL REFERENCES minigame_rounds(id) ON DELETE CASCADE,
    position        SMALLINT     NOT NULL,
    game_type       VARCHAR(32)  NOT NULL,
    prompt          JSONB        NOT NULL,
    options         JSONB,
    expected_answer VARCHAR(255) NOT NULL,
    answer          VARCHAR(255),
    is_correct      BOOLEAN,
    xp_earned       SMALLINT     NOT NULL DEFAULT 0,
    attempt_id      VARCHAR(64),
    issued_at       TIMESTAMP    NOT NULL,
    answered_at     TIMESTAMP,
    CONSTRAINT uk_round_question_position UNIQUE (round_id, position),
    CONSTRAINT uk_round_question_attempt UNIQUE (round_id, attempt_id),
    CONSTRAINT chk_round_question_position CHECK (position BETWEEN 1 AND 4),
    CONSTRAINT chk_round_question_game_type
        CHECK (game_type IN ('MATCHING_FLASH', 'LISTEN_CHOOSE', 'WORD_SCRAMBLE', 'FILL_CONTEXT'))
);
