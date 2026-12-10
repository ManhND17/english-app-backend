-- No app ever played the partner's voice sentence by sentence (speaking.segmented-audio stayed off), so its table goes;
-- speaking_turns.audio_data keeps the whole reply. recorded_at and metrics_version were written but never read:
-- created_at dates the turn and the metrics JSON carries its own version.
DROP TABLE IF EXISTS speaking_turn_audio_segments;
ALTER TABLE speaking_turns
    DROP COLUMN IF EXISTS recorded_at,
    DROP COLUMN IF EXISTS metrics_version;
