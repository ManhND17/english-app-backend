-- Group chat, per-member read pointers, and message actions (reply / edit / recall / system notes).

-- 1. Conversation kind and group metadata. Direct chats keep using student_id / teacher_id as their
--    unique pair; group chats leave both empty.
ALTER TABLE chat_conversations
    ADD COLUMN type VARCHAR(10) NOT NULL DEFAULT 'DIRECT',
    ADD COLUMN name VARCHAR(150),
    ADD COLUMN avatar_url VARCHAR(1000),
    ADD COLUMN created_by BIGINT REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE chat_conversations ALTER COLUMN student_id DROP NOT NULL;
ALTER TABLE chat_conversations ALTER COLUMN teacher_id DROP NOT NULL;

-- 2. One row per participant; holds each member's read pointer.
CREATE TABLE chat_conversation_members (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(10) NOT NULL DEFAULT 'MEMBER',
    last_read_id BIGINT NOT NULL DEFAULT 0,
    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_conversation_members UNIQUE (conversation_id, user_id)
);

CREATE INDEX idx_chat_conversation_members_user ON chat_conversation_members(user_id);

-- Backfill both participants of every existing direct conversation, carrying their read pointers over.
INSERT INTO chat_conversation_members (conversation_id, user_id, role, last_read_id, joined_at)
SELECT id, student_id, 'MEMBER', student_last_read_id, created_at
FROM chat_conversations WHERE student_id IS NOT NULL
UNION ALL
SELECT id, teacher_id, 'MEMBER', teacher_last_read_id, created_at
FROM chat_conversations WHERE teacher_id IS NOT NULL
ON CONFLICT (conversation_id, user_id) DO NOTHING;

ALTER TABLE chat_conversations DROP COLUMN student_last_read_id;
ALTER TABLE chat_conversations DROP COLUMN teacher_last_read_id;

-- 3. Message actions.
ALTER TABLE chat_messages
    ADD COLUMN kind VARCHAR(10) NOT NULL DEFAULT 'USER',
    ADD COLUMN reply_to_id BIGINT REFERENCES chat_messages(id) ON DELETE SET NULL,
    ADD COLUMN edited_at TIMESTAMP,
    ADD COLUMN deleted_at TIMESTAMP;
