-- V136 copied each topic's icon onto every word without an image, so whole topics show one
-- unrelated photo. A missing image is better than a wrong one: IMAGE_PICK_WORD skips blank images.
-- ARASAAC pictograms are left alone; they are per-concept and may legitimately repeat.

CREATE TEMP TABLE vocabulary_image_clear AS
SELECT v.id
FROM vocabulary v
WHERE v.image_url IS NOT NULL
  AND COALESCE(v.attribution ->> 'imageUrl', '') <> 'ARASAAC'
  AND (
        btrim(v.image_url) = ''
     OR v.image_url ~* '(istockphoto\.com|shutterstock\.com|pixabay\.com/[a-z/-]*download)'
     OR EXISTS (SELECT 1 FROM topics t WHERE t.icon_url = v.image_url)
     OR EXISTS (SELECT 1 FROM vocabulary o WHERE o.image_url = v.image_url AND o.id <> v.id)
  );

UPDATE vocabulary v
SET image_url = NULL,
    attribution = CASE WHEN v.attribution IS NULL THEN NULL ELSE v.attribution - 'imageUrl' END
FROM vocabulary_image_clear c
WHERE v.id = c.id;

DROP TABLE vocabulary_image_clear;
