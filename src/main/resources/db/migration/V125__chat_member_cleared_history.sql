-- "Delete chat" hides a conversation's history for one member only: messages with id <= cleared_before_id are
-- no longer shown to that member, and the conversation leaves their list until a newer message arrives.
ALTER TABLE chat_conversation_members
    ADD COLUMN cleared_before_id BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN cleared_at TIMESTAMP;
