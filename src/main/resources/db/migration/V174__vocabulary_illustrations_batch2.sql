-- Second batch of team-drawn illustrations; same Cloudinary layout as V173.

CREATE TEMPORARY TABLE vocabulary_illustration_pick (word_key VARCHAR(150) NOT NULL) ON COMMIT DROP;

INSERT INTO vocabulary_illustration_pick (word_key) VALUES
    ('ambulance'),
    ('astronaut'),
    ('castle'),
    ('drawer'),
    ('factory'),
    ('firewood'),
    ('folder'),
    ('forest'),
    ('ice'),
    ('insect'),
    ('keyboard'),
    ('keychain'),
    ('lake'),
    ('lotion'),
    ('magnet'),
    ('menu'),
    ('nail'),
    ('postcard'),
    ('pottery'),
    ('projector'),
    ('sand'),
    ('satellite'),
    ('scanner'),
    ('shell'),
    ('shredder'),
    ('skyscraper'),
    ('smoothie'),
    ('snorkel'),
    ('statue'),
    ('subway'),
    ('sugar'),
    ('sunscreen'),
    ('swimsuit'),
    ('temple'),
    ('tire'),
    ('towel'),
    ('tower'),
    ('tram'),
    ('tunnel'),
    ('wheel');

UPDATE vocabulary v
SET image_url = 'https://res.cloudinary.com/yzcvxffj/image/upload/english-app/images/vocabulary/' || p.word_key || '.png',
    attribution = COALESCE(v.attribution, '{}'::jsonb) || jsonb_build_object('imageUrl', 'PROJECT_AUTHORED')
FROM vocabulary_illustration_pick p
WHERE LOWER(v.word) = p.word_key
  AND v.image_url IS NULL;

DROP TABLE vocabulary_illustration_pick;
