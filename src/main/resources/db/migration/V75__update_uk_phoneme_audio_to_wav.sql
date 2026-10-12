-- =========================================================================
-- V75: Cập nhật đường dẫn audio UK cho âm /e/ và 24 phụ âm sang file .wav sạch
-- Đồng bộ chuẩn xác theo hệ thống âm thanh isolated phonemes chất lượng cao
-- =========================================================================

-- 1. Nguyên âm e ngắn
UPDATE ipa_phonemes 
SET audio_female_url = '/audio/ipa/uk/p05.wav' 
WHERE symbol = 'e';

-- 2. Phụ âm (Consonants - 24 âm)
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p21.wav' WHERE symbol = 'p';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p22.wav' WHERE symbol = 'b';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p23.wav' WHERE symbol = 't';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p24.wav' WHERE symbol = 'd';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p25.wav' WHERE symbol = 'tʃ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p26.wav' WHERE symbol = 'dʒ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p27.wav' WHERE symbol = 'k';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p28.wav' WHERE symbol IN ('ɡ', 'g');
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p29.wav' WHERE symbol = 'f';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p30.wav' WHERE symbol = 'v';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p31.wav' WHERE symbol = 'θ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p32.wav' WHERE symbol = 'ð';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p33.wav' WHERE symbol = 's';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p34.wav' WHERE symbol = 'z';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p35.wav' WHERE symbol = 'ʃ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p36.wav' WHERE symbol = 'ʒ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p37.wav' WHERE symbol = 'm';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p38.wav' WHERE symbol = 'n';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p39.wav' WHERE symbol = 'ŋ';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p40.wav' WHERE symbol = 'h';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p41.wav' WHERE symbol = 'l';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p42.wav' WHERE symbol = 'r';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p43.wav' WHERE symbol = 'w';
UPDATE ipa_phonemes SET audio_female_url = '/audio/ipa/uk/p44.wav' WHERE symbol = 'j';
