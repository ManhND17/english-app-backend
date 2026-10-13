# Placement question bank and listening media runbook

## Content policy

- Placement items are original NexLingo content. Do not copy commercial placement exams.
- Level design follows the Council of Europe CEFR Companion Volume and self-assessment grid:
  - https://www.coe.int/en/web/common-european-framework-reference-languages/cefr-companion-volume-and-its-language-versions
  - https://www.coe.int/en/web/portfolio/self%20-assessment-grid
- `V78__curate_placement_question_bank.sql` retains historical rows but deactivates every legacy
  item without review provenance. It adds a complete bank of five original items for every
  CEFR level A1-C2 and every tested skill: 150 items in total.
- Listening transcripts are server-only. Learner responses contain only `audioUrl`, question and
  options.
- Multiple-choice options are deterministically shuffled from `sessionId + questionId`. A retry in
  the same session receives the same order, while answer positions vary across sessions.
- Pronunciation uses a level-appropriate `referenceText` rather than treating rare single words as
  evidence of advanced CEFR ability. `word` remains as a backward-compatible alias for Flutter;
  new clients should display `referenceText` when present.

## Pronunciation progression

- A1: short familiar chunks; core vowel/consonant contrasts and intelligibility.
- A2: familiar sentences; basic word stress and connected function words.
- B1: connected sentences; stress, consonant clusters and sentence rhythm.
- B2: longer utterances; linking, reductions and stable multisyllabic stress.
- C1: complex clauses; sustained intelligibility and prosodic control.
- C2: nuanced academic sentences; precise stress, rhythm and natural intonation.

Every published pronunciation item must provide matching `word`, `referenceText`, and
`correctAnswer` values, plus `ipaTranscription` and `assessmentFocus`. The backend sends only the
server-owned correct answer to Azure Speech as the assessment reference.

## Why Listening rows start inactive

A Flyway migration must not call Azure. New Listening rows therefore use
`publicationStatus=APPROVED_PENDING_AUDIO`, `is_active=false`, and no media URL. The media endpoint:

1. validates the question and CEFR-specific transcript length;
2. calls an allow-listed Azure neural English voice;
3. rejects empty/truncated output;
4. uploads the MP3 to long-lived Azure Blob storage;
5. validates the returned HTTPS URL;
6. changes the item to `PUBLISHED` and activates it.

Microsoft documents Azure neural text-to-speech as human-like synthesized speech:
https://learn.microsoft.com/en-us/azure/ai-services/speech-service/text-to-speech

Placement requests never synthesize audio on demand.

## Production rollout

Required application settings:

```text
AZURE_SPEECH_KEY
AZURE_SPEECH_REGION
AZURE_STORAGE_CONNECTION_STRING
AZURE_STORAGE_CONTAINER_NAME
```

After deploying the release and confirming Flyway V78 succeeded, call once with an ADMIN access
token:

```http
POST /api/v1/admin/questions/listening-media/generate-missing
Authorization: Bearer <admin-access-token>
```

Expected response fields:

- `generated`: new MP3 files uploaded;
- `activated`: staged reviewed items published;
- `skipped`: items that already have trusted media;
- `deactivatedInvalid`: legacy active items rejected by the quality gate;
- `failed` and `failures`: items needing investigation or a retry.

The operation is retry-safe for successful items: trusted existing URLs are skipped. A transient
Azure failure is reported but does not deactivate a content-valid item.

## Verification queries

```sql
-- Must be zero.
SELECT count(*)
FROM questions
WHERE is_active = true
  AND lower(coalesce(placement_audio_url, '')) LIKE '%soundhelix.com%';

-- Must return at least five ready rows for each CEFR level after media generation.
SELECT cefr_level, count(*)
FROM questions
WHERE skill = 'LISTENING'
  AND is_active = true
  AND placement_audio_url LIKE 'https://%'
  AND content_json->>'source' = 'NEXLINGO_ORIGINAL'
GROUP BY cefr_level
ORDER BY cefr_level;

-- Must be zero after a completely successful media run.
SELECT count(*)
FROM questions
WHERE content_json->>'publicationStatus' = 'APPROVED_PENDING_AUDIO';
```

## Smoke test

1. Start a fresh placement session.
2. Finish all 20 questions; verify exactly four questions per skill and no repeated question ID.
3. For every Listening item, verify the URL returns playable `audio/mpeg` and the speech matches
   the private transcript and selected answer.
4. Run sessions with correct and incorrect answers so A1-C2 selection paths are exercised.
5. Confirm learner responses never expose `transcript`, `correctAnswer`, `source`, or
   `publicationStatus`.
6. Retry the same multiple-choice question and confirm its option order stays stable; start another
   session and confirm the order is not globally fixed.
7. Record at least one pronunciation item per CEFR level and confirm Azure scores the complete
   `referenceText`, not only the former single-word prompt.
