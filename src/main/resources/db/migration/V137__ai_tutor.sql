-- AI tutor: knowledge base (kb_*) and conversations (ai_*). docs/ai_tutor/ai_tutor_design.md §1.
-- Supabase keeps extensions in the "extensions" schema; an older project may have them in public.
-- Resolving through both keeps this migration and the runtime queries working either way.
CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA extensions;
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA extensions;
SET LOCAL search_path = public, extensions;

-- unaccent() is only STABLE, so a generated column cannot call it directly.
CREATE OR REPLACE FUNCTION tutor_unaccent(input TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
    SET search_path = public, extensions
AS $$ SELECT unaccent('unaccent', input) $$;

CREATE TABLE ai_conversation (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    document_id         BIGINT,
    title               VARCHAR(120),
    summary             TEXT,
    summarized_until_id BIGINT,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);
CREATE INDEX idx_ai_conversation_user_updated ON ai_conversation (user_id, updated_at DESC);

CREATE TABLE kb_document (
    id                BIGSERIAL PRIMARY KEY,
    kind              VARCHAR(12)  NOT NULL,
    material_id       BIGINT UNIQUE REFERENCES teaching_materials (id) ON DELETE CASCADE,
    course_id         BIGINT REFERENCES classes (id) ON DELETE CASCADE,
    conversation_id   BIGINT,
    owner_id          BIGINT REFERENCES users (id) ON DELETE SET NULL,
    title             VARCHAR(300) NOT NULL,
    file_type         VARCHAR(10)  NOT NULL,
    file_hash         VARCHAR(64),
    status            VARCHAR(12)  NOT NULL,
    error             VARCHAR(255),
    attempts          INTEGER      NOT NULL DEFAULT 0,
    page_count        INTEGER,
    char_count        INTEGER,
    truncated         BOOLEAN      NOT NULL DEFAULT FALSE,
    extracted_text    TEXT,
    summary           TEXT,
    summary_file_hash VARCHAR(64),
    expires_at        TIMESTAMP,
    created_at        TIMESTAMP    NOT NULL,
    updated_at        TIMESTAMP    NOT NULL,
    CONSTRAINT ck_kb_document_kind CHECK (
        (kind = 'MATERIAL' AND material_id IS NOT NULL AND course_id IS NOT NULL)
        OR (kind = 'ATTACHMENT' AND conversation_id IS NOT NULL)),
    CONSTRAINT ck_kb_document_status CHECK (status IN ('PENDING', 'PROCESSING', 'READY', 'NO_TEXT', 'FAILED'))
);
CREATE INDEX idx_kb_document_status ON kb_document (status);
CREATE INDEX idx_kb_document_conversation ON kb_document (conversation_id);
CREATE INDEX idx_kb_document_expires ON kb_document (expires_at) WHERE expires_at IS NOT NULL;

-- The two tables point at each other, so these keys are added once both exist.
ALTER TABLE kb_document
    ADD CONSTRAINT fk_kb_document_conversation
        FOREIGN KEY (conversation_id) REFERENCES ai_conversation (id) ON DELETE CASCADE;
ALTER TABLE ai_conversation
    ADD CONSTRAINT fk_ai_conversation_document
        FOREIGN KEY (document_id) REFERENCES kb_document (id) ON DELETE SET NULL;

CREATE TABLE kb_chunk (
    id              BIGSERIAL PRIMARY KEY,
    source_type     VARCHAR(20)  NOT NULL,
    source_id       BIGINT       NOT NULL,
    chunk_index     INTEGER      NOT NULL DEFAULT 0,
    -- What a citation or suggested action opens: exercise, grammar point, word, course material or attachment.
    ref_id          BIGINT       NOT NULL,
    document_id     BIGINT REFERENCES kb_document (id) ON DELETE CASCADE,
    course_id       BIGINT,
    conversation_id BIGINT,
    title           VARCHAR(300) NOT NULL,
    page_from       INTEGER,
    page_to         INTEGER,
    cefr            VARCHAR(2),
    grammar_code    VARCHAR(50),
    content         TEXT         NOT NULL,
    content_hash    VARCHAR(64)  NOT NULL,
    embedding       vector(768)  NOT NULL,
    tsv             tsvector GENERATED ALWAYS AS
                        (to_tsvector('simple', tutor_unaccent(title || ' ' || content))) STORED,
    updated_at      TIMESTAMP    NOT NULL,
    CONSTRAINT uq_kb_chunk_source UNIQUE (source_type, source_id, chunk_index),
    CONSTRAINT ck_kb_chunk_source_type
        CHECK (source_type IN ('GRAMMAR_POINT', 'EXERCISE_ITEM', 'VOCABULARY', 'MATERIAL', 'ATTACHMENT'))
);
CREATE INDEX idx_kb_chunk_embedding ON kb_chunk USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_kb_chunk_tsv ON kb_chunk USING gin (tsv);
CREATE INDEX idx_kb_chunk_type_course ON kb_chunk (source_type, course_id);
CREATE INDEX idx_kb_chunk_conversation ON kb_chunk (conversation_id) WHERE conversation_id IS NOT NULL;
CREATE INDEX idx_kb_chunk_document ON kb_chunk (document_id) WHERE document_id IS NOT NULL;
CREATE INDEX idx_kb_chunk_grammar_code ON kb_chunk (grammar_code) WHERE grammar_code IS NOT NULL;

CREATE TABLE kb_relation (
    from_code VARCHAR(50) NOT NULL,
    to_code   VARCHAR(50) NOT NULL,
    relation  VARCHAR(20) NOT NULL,
    PRIMARY KEY (from_code, to_code, relation),
    CONSTRAINT ck_kb_relation CHECK (relation IN ('PREREQUISITE', 'CONTRAST', 'RELATED'))
);

CREATE TABLE ai_message (
    id                BIGSERIAL PRIMARY KEY,
    conversation_id   BIGINT      NOT NULL REFERENCES ai_conversation (id) ON DELETE CASCADE,
    role              VARCHAR(10) NOT NULL,
    mode              VARCHAR(10) NOT NULL DEFAULT 'ASK',
    document_id       BIGINT,
    content           TEXT        NOT NULL,
    citations         JSONB,
    actions           JSONB,
    status            VARCHAR(12) NOT NULL,
    client_message_id VARCHAR(100),
    input_tokens      INTEGER,
    output_tokens     INTEGER,
    latency_ms        INTEGER,
    model             VARCHAR(60),
    created_at        TIMESTAMP   NOT NULL,
    updated_at        TIMESTAMP   NOT NULL,
    CONSTRAINT uq_ai_message_client UNIQUE (conversation_id, client_message_id),
    CONSTRAINT ck_ai_message_role CHECK (role IN ('USER', 'ASSISTANT')),
    CONSTRAINT ck_ai_message_mode CHECK (mode IN ('ASK', 'SUMMARY')),
    CONSTRAINT ck_ai_message_status CHECK (status IN ('STREAMING', 'COMPLETED', 'CANCELLED', 'FAILED'))
);
CREATE INDEX idx_ai_message_conversation ON ai_message (conversation_id, id);
CREATE INDEX idx_ai_message_created ON ai_message (created_at);
CREATE INDEX idx_ai_message_streaming ON ai_message (updated_at) WHERE status = 'STREAMING';

-- CONTRAST pairs are stored in both directions; PREREQUISITE reads "from must be learned before to".
INSERT INTO kb_relation (from_code, to_code, relation) VALUES
    ('BE_PRESENT', 'PRESENT_SIMPLE', 'PREREQUISITE'),
    ('BE_PRESENT', 'PRESENT_CONTINUOUS', 'PREREQUISITE'),
    ('BE_PRESENT', 'THERE_IS_ARE', 'PREREQUISITE'),
    ('PRESENT_SIMPLE', 'PRESENT_CONTINUOUS', 'CONTRAST'),
    ('PRESENT_CONTINUOUS', 'PRESENT_SIMPLE', 'CONTRAST'),
    ('PRESENT_SIMPLE', 'ADVERBS_FREQUENCY_MANNER', 'RELATED'),
    ('PRESENT_SIMPLE', 'QUESTION_FORMS', 'PREREQUISITE'),
    ('PRESENT_SIMPLE', 'PAST_SIMPLE', 'PREREQUISITE'),
    ('NOUN_PLURALS', 'COUNTABLE_UNCOUNTABLE', 'PREREQUISITE'),
    ('ARTICLES', 'COUNTABLE_UNCOUNTABLE', 'RELATED'),
    ('THERE_IS_ARE', 'COUNTABLE_UNCOUNTABLE', 'RELATED'),
    ('PAST_SIMPLE', 'PAST_CONTINUOUS', 'CONTRAST'),
    ('PAST_CONTINUOUS', 'PAST_SIMPLE', 'CONTRAST'),
    ('PAST_SIMPLE', 'PRESENT_PERFECT', 'PREREQUISITE'),
    ('PAST_SIMPLE', 'PAST_PERFECT', 'PREREQUISITE'),
    ('PRESENT_PERFECT', 'PAST_SIMPLE', 'CONTRAST'),
    ('PAST_SIMPLE', 'PRESENT_PERFECT', 'CONTRAST'),
    ('PRESENT_PERFECT', 'PRESENT_PERFECT_VS_PAST', 'PREREQUISITE'),
    ('PAST_SIMPLE', 'PRESENT_PERFECT_VS_PAST', 'PREREQUISITE'),
    ('PAST_PERFECT', 'PAST_SIMPLE', 'CONTRAST'),
    ('PAST_SIMPLE', 'PAST_PERFECT', 'CONTRAST'),
    ('PRESENT_PERFECT', 'PAST_PERFECT', 'RELATED'),
    ('PRESENT_CONTINUOUS', 'FUTURE_FORMS', 'RELATED'),
    ('FUTURE_FORMS', 'FUTURE_CONTINUOUS_PERFECT', 'PREREQUISITE'),
    ('FUTURE_FORMS', 'CONDITIONAL_1', 'PREREQUISITE'),
    ('CONDITIONAL_1', 'CONDITIONAL_2', 'CONTRAST'),
    ('CONDITIONAL_2', 'CONDITIONAL_1', 'CONTRAST'),
    ('CONDITIONAL_1', 'CONDITIONAL_2', 'PREREQUISITE'),
    ('CONDITIONAL_2', 'CONDITIONAL_3', 'CONTRAST'),
    ('CONDITIONAL_3', 'CONDITIONAL_2', 'CONTRAST'),
    ('CONDITIONAL_2', 'CONDITIONAL_3', 'PREREQUISITE'),
    ('PAST_PERFECT', 'CONDITIONAL_3', 'PREREQUISITE'),
    ('CONDITIONAL_2', 'MIXED_CONDITIONALS', 'PREREQUISITE'),
    ('CONDITIONAL_3', 'MIXED_CONDITIONALS', 'PREREQUISITE'),
    ('MIXED_CONDITIONALS', 'CONDITIONAL_3', 'CONTRAST'),
    ('CONDITIONAL_3', 'MIXED_CONDITIONALS', 'CONTRAST'),
    ('MODALS_BASIC', 'MODALS_DEDUCTION', 'PREREQUISITE'),
    ('MODALS_BASIC', 'MODALS_DEDUCTION', 'CONTRAST'),
    ('MODALS_DEDUCTION', 'MODALS_BASIC', 'CONTRAST'),
    ('PRESENT_PERFECT', 'MODALS_DEDUCTION', 'RELATED'),
    ('PASSIVE_VOICE', 'ADVANCED_PASSIVE_CAUSATIVE', 'PREREQUISITE'),
    ('PASSIVE_VOICE', 'ADVANCED_PASSIVE_CAUSATIVE', 'CONTRAST'),
    ('ADVANCED_PASSIVE_CAUSATIVE', 'PASSIVE_VOICE', 'CONTRAST'),
    ('PAST_SIMPLE', 'PASSIVE_VOICE', 'PREREQUISITE'),
    ('PRONOUNS_POSSESSIVES', 'RELATIVE_CLAUSES', 'PREREQUISITE'),
    ('RELATIVE_CLAUSES', 'PARTICIPLE_CLAUSES', 'PREREQUISITE'),
    ('RELATIVE_CLAUSES', 'PARTICIPLE_CLAUSES', 'CONTRAST'),
    ('PARTICIPLE_CLAUSES', 'RELATIVE_CLAUSES', 'CONTRAST'),
    ('PAST_PERFECT', 'REPORTED_SPEECH', 'PREREQUISITE'),
    ('QUESTION_FORMS', 'REPORTED_SPEECH', 'PREREQUISITE'),
    ('GERUNDS_INFINITIVES', 'PARTICIPLE_CLAUSES', 'RELATED'),
    ('COMPARATIVES', 'ADVERBS_FREQUENCY_MANNER', 'RELATED')
ON CONFLICT DO NOTHING;
