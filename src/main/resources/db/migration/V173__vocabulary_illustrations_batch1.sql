-- Flat illustrations drawn by the team for concrete words that V172 left without a picture.
-- Files are uploaded to Cloudinary under english-app/images/vocabulary/<word>.png before this runs.

CREATE TEMPORARY TABLE vocabulary_illustration_pick (word_key VARCHAR(150) NOT NULL) ON COMMIT DROP;

INSERT INTO vocabulary_illustration_pick (word_key) VALUES
    ('anchor'),
    ('backpack'),
    ('bus'),
    ('calculator'),
    ('campfire'),
    ('coffee'),
    ('compass'),
    ('cup'),
    ('envelope'),
    ('flashlight'),
    ('glove'),
    ('helmet'),
    ('island'),
    ('juice'),
    ('laptop'),
    ('leaf'),
    ('lipstick'),
    ('microphone'),
    ('microscope'),
    ('milk'),
    ('passport'),
    ('perfume'),
    ('pot'),
    ('printer'),
    ('razor'),
    ('rocket'),
    ('seed'),
    ('shampoo'),
    ('shovel'),
    ('stapler'),
    ('straw'),
    ('suitcase'),
    ('taxi'),
    ('tea'),
    ('telescope'),
    ('tent'),
    ('ticket'),
    ('toothpaste'),
    ('train'),
    ('volcano');

UPDATE vocabulary v
SET image_url = 'https://res.cloudinary.com/yzcvxffj/image/upload/english-app/images/vocabulary/' || p.word_key || '.png',
    attribution = COALESCE(v.attribution, '{}'::jsonb) || jsonb_build_object('imageUrl', 'PROJECT_AUTHORED')
FROM vocabulary_illustration_pick p
WHERE LOWER(v.word) = p.word_key
  AND v.image_url IS NULL;

DROP TABLE vocabulary_illustration_pick;
