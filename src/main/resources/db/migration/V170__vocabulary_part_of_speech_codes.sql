-- part_of_speech held free text from CEFR-J ("noun, verb", "do-verb", "modal auxiliary"). It now holds PartOfSpeech
-- codes separated by commas, main one first. Names the enum does not know are dropped; a word left with none gets NULL.
-- Idempotent: codes written by this migration map to themselves.

UPDATE vocabulary v
SET part_of_speech = (
    SELECT string_agg(mapped.code, ',' ORDER BY mapped.first_position)
    FROM (
        SELECT code, MIN(ord) AS first_position
        FROM (
            SELECT t.ord,
                   CASE lower(btrim(replace(t.token, '_', ' ')))
                       WHEN 'noun' THEN 'NOUN'
                       WHEN 'verb' THEN 'VERB'
                       WHEN 'do-verb' THEN 'VERB'
                       WHEN 'be-verb' THEN 'VERB'
                       WHEN 'have-verb' THEN 'VERB'
                       WHEN 'modal auxiliary' THEN 'MODAL_VERB'
                       WHEN 'modal verb' THEN 'MODAL_VERB'
                       WHEN 'phrasal verb' THEN 'PHRASAL_VERB'
                       WHEN 'adjective' THEN 'ADJECTIVE'
                       WHEN 'adverb' THEN 'ADVERB'
                       WHEN 'pronoun' THEN 'PRONOUN'
                       WHEN 'preposition' THEN 'PREPOSITION'
                       WHEN 'conjunction' THEN 'CONJUNCTION'
                       WHEN 'determiner' THEN 'DETERMINER'
                       WHEN 'article' THEN 'DETERMINER'
                       WHEN 'interjection' THEN 'INTERJECTION'
                       WHEN 'number' THEN 'NUMERAL'
                       WHEN 'numeral' THEN 'NUMERAL'
                       WHEN 'phrase' THEN 'PHRASE'
                   END AS code
            FROM regexp_split_to_table(v.part_of_speech, ',') WITH ORDINALITY AS t(token, ord)
        ) tokens
        WHERE code IS NOT NULL
        GROUP BY code
    ) mapped
)
WHERE v.part_of_speech IS NOT NULL;
