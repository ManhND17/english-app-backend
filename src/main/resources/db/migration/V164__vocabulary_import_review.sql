-- Bulk import of vocabulary from open datasets, and the maker-checker review that every imported word goes through
-- before students see it.

ALTER TABLE vocabulary DROP CONSTRAINT IF EXISTS vocabulary_status_check;
ALTER TABLE vocabulary ADD CONSTRAINT vocabulary_status_check
    CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'REJECTED'));

CREATE TABLE IF NOT EXISTS content_sources (
    code             VARCHAR(30)  PRIMARY KEY,
    name             VARCHAR(150) NOT NULL,
    url              VARCHAR(500),
    license          VARCHAR(200) NOT NULL,
    attribution_text TEXT         NOT NULL,
    sort_order       SMALLINT     NOT NULL DEFAULT 0,
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO content_sources (code, name, url, license, attribution_text, sort_order) VALUES
    ('CEFR_J', 'CEFR-J Wordlist', 'https://github.com/openlanguageprofiles/olp-en-cefrj',
     'Miễn phí cho nghiên cứu và thương mại, bắt buộc trích dẫn',
     'The CEFR-J Wordlist Version 1.5. Compiled by Yukio Tono, Tokyo University of Foreign Studies. Copyright Tono Laboratory, TUFS.',
     10),
    ('OCTANOVE', 'Octanove Vocabulary Profile C1/C2', 'https://github.com/openlanguageprofiles/olp-en-cefrj',
     'CC BY-SA 4.0',
     'Octanove Vocabulary Profile C1/C2 version 1.0 by Octanove Labs, licensed under CC BY-SA 4.0.',
     20),
    ('WIKTIONARY', 'Wiktionary (trích xuất bởi Kaikki.org)', 'https://kaikki.org/dictionary/',
     'CC BY-SA 4.0 và GFDL',
     'Nghĩa và câu ví dụ lấy từ Wiktionary, trích xuất bởi Kaikki.org (wiktextract, Tatu Ylonen), theo giấy phép CC BY-SA 4.0.',
     30),
    ('IPA_DICT', 'ipa-dict (en_US, dựa trên CMUdict)', 'https://github.com/open-dict-data/ipa-dict',
     'MIT (dữ liệu gốc CMUdict: BSD-2-Clause)',
     'Phiên âm IPA từ open-dict-data/ipa-dict (MIT), dựa trên CMU Pronouncing Dictionary.',
     40),
    ('AZURE_TTS', 'Microsoft Azure Text-to-Speech', 'https://azure.microsoft.com/products/ai-services/text-to-speech',
     'Dịch vụ thương mại theo điều khoản Microsoft Azure',
     'Âm thanh phát âm được tạo bằng Microsoft Azure Text-to-Speech.',
     50),
    ('AI_ASSISTED', 'Nội dung do AI hỗ trợ soạn', NULL,
     'Nội dung của ứng dụng, đã qua kiểm duyệt',
     'Một phần nghĩa, câu ví dụ và chủ đề do AI đề xuất và được người kiểm duyệt của ứng dụng xác nhận.',
     60)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS vocabulary_import_batches (
    id                    BIGSERIAL PRIMARY KEY,
    file_name             VARCHAR(255) NOT NULL,
    status                VARCHAR(20)  NOT NULL,
    total_count           INT          NOT NULL,
    manual_reviewed_count INT          NOT NULL DEFAULT 0,
    created_by            BIGINT REFERENCES users (id) ON DELETE SET NULL,
    created_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at           TIMESTAMP,
    CONSTRAINT ck_vocabulary_import_batch_status CHECK (status IN ('RUNNING', 'DONE'))
);

CREATE INDEX IF NOT EXISTS idx_vocabulary_import_batches_created ON vocabulary_import_batches (created_at DESC, id DESC);

CREATE TABLE IF NOT EXISTS vocabulary_import_items (
    id            BIGSERIAL PRIMARY KEY,
    batch_id      BIGINT       NOT NULL REFERENCES vocabulary_import_batches (id) ON DELETE CASCADE,
    line_no       INT          NOT NULL,
    word          VARCHAR(150) NOT NULL,
    payload       JSONB,
    status        VARCHAR(20)  NOT NULL,
    error         VARCHAR(500),
    vocabulary_id BIGINT REFERENCES vocabulary (id) ON DELETE SET NULL,
    processed_at  TIMESTAMP,
    CONSTRAINT uk_vocabulary_import_item_line UNIQUE (batch_id, line_no),
    CONSTRAINT ck_vocabulary_import_item_status CHECK (status IN ('PENDING', 'CREATED', 'SKIPPED', 'FAILED', 'INVALID'))
);

CREATE INDEX IF NOT EXISTS idx_vocabulary_import_items_batch_status ON vocabulary_import_items (batch_id, status, id);
CREATE INDEX IF NOT EXISTS idx_vocabulary_import_items_vocabulary ON vocabulary_import_items (vocabulary_id);

ALTER TABLE vocabulary
    ADD COLUMN IF NOT EXISTS part_of_speech  VARCHAR(100),
    ADD COLUMN IF NOT EXISTS source          VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN IF NOT EXISTS attribution     JSONB,
    ADD COLUMN IF NOT EXISTS quality_flags   VARCHAR(300),
    ADD COLUMN IF NOT EXISTS import_batch_id BIGINT REFERENCES vocabulary_import_batches (id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS updated_by      BIGINT REFERENCES users (id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_by     BIGINT REFERENCES users (id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS reviewed_at     TIMESTAMP,
    ADD COLUMN IF NOT EXISTS review_note     VARCHAR(500);

ALTER TABLE vocabulary DROP CONSTRAINT IF EXISTS ck_vocabulary_source;
ALTER TABLE vocabulary ADD CONSTRAINT ck_vocabulary_source CHECK (source IN ('MANUAL', 'AI_GENERATED', 'IMPORTED'));

CREATE INDEX IF NOT EXISTS idx_vocabulary_status ON vocabulary (status);
CREATE INDEX IF NOT EXISTS idx_vocabulary_import_batch ON vocabulary (import_batch_id);
CREATE INDEX IF NOT EXISTS idx_vocabulary_updated_by ON vocabulary (updated_by);
CREATE INDEX IF NOT EXISTS idx_vocabulary_reviewed_by ON vocabulary (reviewed_by);
