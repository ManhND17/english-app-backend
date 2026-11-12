-- Richer chat attachments: keep the original file name, a coarse kind (IMAGE/VIDEO/AUDIO/FILE)
-- and the size so the UI can render images, video, audio and document files differently.
ALTER TABLE chat_messages
    ADD COLUMN attachment_name VARCHAR(255),
    ADD COLUMN attachment_type VARCHAR(20),
    ADD COLUMN attachment_size BIGINT;
