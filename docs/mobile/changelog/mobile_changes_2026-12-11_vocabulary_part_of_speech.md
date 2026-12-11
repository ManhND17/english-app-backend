# Vocabulary: part of speech (2026-12-11)

## Breaking change on vocabulary responses

`partOfSpeech` (free text, e.g. `"noun"`, often null) is replaced by `partsOfSpeech`: an array of codes, main one first, empty when unknown.

```json
{ "word": "book", "partsOfSpeech": ["NOUN", "VERB"] }
```

Codes: `NOUN`, `VERB`, `MODAL_VERB`, `PHRASAL_VERB`, `ADJECTIVE`, `ADVERB`, `PRONOUN`, `PREPOSITION`, `CONJUNCTION`, `DETERMINER`, `INTERJECTION`, `NUMERAL`, `PHRASE`.

Map codes to display labels in the app; unknown codes should be ignored so new values do not break old clients.

## Filter

`GET /api/v1/vocabulary?partOfSpeech=VERB` matches words that have that code (`VERB` does not match `PHRASAL_VERB`).

## Data

Migration V170 converts legacy text to codes; V171 fills the words that had none. Words filled by AI assistance are marked `attribution.partOfSpeech = AI_ASSISTED` pending teacher review.
