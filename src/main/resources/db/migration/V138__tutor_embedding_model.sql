-- The model that wrote each vector, e.g. 'openai:text-embedding-3-small:768'. Vectors of different models cannot be
-- compared: searches only use chunks of the current model, and the others are embedded again.
ALTER TABLE kb_chunk ADD COLUMN IF NOT EXISTS embedding_model VARCHAR(100);
CREATE INDEX IF NOT EXISTS idx_kb_chunk_embedding_model ON kb_chunk (embedding_model);
