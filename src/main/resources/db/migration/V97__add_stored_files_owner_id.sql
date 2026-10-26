ALTER TABLE stored_files ADD COLUMN owner_id BIGINT REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX idx_stored_files_owner_id ON stored_files(owner_id);
CREATE INDEX idx_stored_files_url ON stored_files(url);

UPDATE stored_files sf
   SET owner_id = u.id
  FROM users u
 WHERE sf.url = u.avatar_url
   AND sf.owner_id IS NULL;
