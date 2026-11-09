-- V112: Teacher - Student Chat (Pro Max classes)

CREATE TABLE IF NOT EXISTS chat_conversations (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    teacher_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    last_message_id BIGINT,
    last_message_at TIMESTAMP,
    student_last_read_id BIGINT NOT NULL DEFAULT 0,
    teacher_last_read_id BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_conversations_student_teacher UNIQUE (student_id, teacher_id)
);

CREATE INDEX IF NOT EXISTS idx_chat_conversations_student ON chat_conversations(student_id, last_message_at DESC NULLS LAST);
CREATE INDEX IF NOT EXISTS idx_chat_conversations_teacher ON chat_conversations(teacher_id, last_message_at DESC NULLS LAST);

CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES chat_conversations(id) ON DELETE CASCADE,
    sender_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    client_message_id UUID NOT NULL,
    content TEXT NOT NULL,
    attachment_url VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_chat_messages_sender_client UNIQUE (sender_id, client_message_id)
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_conv_id_desc ON chat_messages(conversation_id, id DESC);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_chat_conversations_last_message'
    ) THEN
        ALTER TABLE chat_conversations
        ADD CONSTRAINT fk_chat_conversations_last_message
        FOREIGN KEY (last_message_id) REFERENCES chat_messages(id) ON DELETE SET NULL;
    END IF;
END $$;

