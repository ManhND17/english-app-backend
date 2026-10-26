UPDATE stored_files sf
   SET owner_id = NULL
 WHERE owner_id IS NOT NULL
   AND (
       EXISTS (SELECT 1 FROM teaching_materials tm WHERE tm.file_url = sf.url)
       OR EXISTS (SELECT 1 FROM skill_exercises se WHERE se.audio_url = sf.url)
       OR EXISTS (SELECT 1 FROM vocabulary v WHERE v.image_url = sf.url)
       OR EXISTS (SELECT 1 FROM ipa_example_words w WHERE w.image_url = sf.url)
       OR EXISTS (SELECT 1 FROM speaking_scenarios ss WHERE ss.ai_role_avatar_url = sf.url AND ss.owner_id IS NULL)
       OR EXISTS (SELECT 1 FROM users u WHERE u.id = sf.owner_id AND u.deleted_at IS NOT NULL)
   );

UPDATE users u
   SET email = LOWER(BTRIM(u.email))
 WHERE u.email <> LOWER(BTRIM(u.email))
   AND NOT EXISTS (
       SELECT 1
         FROM users existing
        WHERE existing.id <> u.id
          AND LOWER(BTRIM(existing.email)) = LOWER(BTRIM(u.email))
   );

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM users
         GROUP BY LOWER(BTRIM(email))
        HAVING COUNT(*) > 1
    ) THEN
        CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_normalized ON users (LOWER(BTRIM(email)));
    END IF;
END $$;
