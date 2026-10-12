-- =========================================================================
-- V74: Chuẩn hóa Tên Tiếng Việt & Audio Cô Lập (Isolated Sounds) Cho 44 Âm IPA
-- Tự động sinh từ frontend standardIpaData.ts chuẩn sư phạm quốc tế
-- =========================================================================

UPDATE ipa_phonemes
SET name_vi = 'Âm i dài',
    audio_male_url = '/audio/ipa/us/p01.wav',
    audio_female_url = '/audio/ipa/uk/p01.mp3',
    pronunciation_tip_vi = 'Nguyên âm dài. Miệng mở nhẹ sang hai bên như đang cười mỉm, nâng cao phần trước lưỡi, ngân dài âm i.'
WHERE symbol = 'iː';
UPDATE ipa_phonemes
SET name_vi = 'Âm i ngắn',
    audio_male_url = '/audio/ipa/us/p02.wav',
    audio_female_url = '/audio/ipa/uk/p02.mp3',
    pronunciation_tip_vi = 'Nguyên âm ngắn. Miệng mở hơi hẹp hơn âm /i:/, môi thả lỏng tự nhiên, phát âm ngắn và dứt khoát.'
WHERE symbol = 'ɪ';
UPDATE ipa_phonemes
SET name_vi = 'Âm u ngắn',
    audio_male_url = '/audio/ipa/us/p03.wav',
    audio_female_url = '/audio/ipa/uk/p03.mp3',
    pronunciation_tip_vi = 'Nguyên âm ngắn. Môi tròn nhẹ nhưng thả lỏng, cuống lưỡi nâng lên cao hướng về ngạc mềm, âm phát dứt khoát.'
WHERE symbol = 'ʊ';
UPDATE ipa_phonemes
SET name_vi = 'Âm u dài',
    audio_male_url = '/audio/ipa/us/p04.wav',
    audio_female_url = '/audio/ipa/uk/p04.mp3',
    pronunciation_tip_vi = 'Nguyên âm dài. Môi chu tròn nhỏ về phía trước, cuống lưỡi nâng cao, phát âm u ngân dài.'
WHERE symbol = 'uː';
UPDATE ipa_phonemes
SET name_vi = 'Âm e ngắn',
    audio_male_url = '/audio/ipa/us/p05.wav',
    audio_female_url = '/audio/ipa/uk/p05.mp3',
    pronunciation_tip_vi = 'Nguyên âm ngắn. Miệng mở rộng vừa phải, khóe miệng hơi căng sang hai bên, phát âm dứt khoát.'
WHERE symbol = 'e';
UPDATE ipa_phonemes
SET name_vi = 'Âm ơ ngắn (Schwa)',
    audio_male_url = '/audio/ipa/us/p06.wav',
    audio_female_url = '/audio/ipa/uk/p06.mp3',
    pronunciation_tip_vi = 'Âm Schwa (phổ biến nhất trong tiếng Anh). Toàn bộ môi, hàm và lưỡi thả lỏng tự nhiên, phát âm nhẹ.'
WHERE symbol = 'ə';
UPDATE ipa_phonemes
SET name_vi = 'Âm ơ dài',
    audio_male_url = '/audio/ipa/us/p07.wav',
    audio_female_url = '/audio/ipa/uk/p07.mp3',
    pronunciation_tip_vi = 'Nguyên âm dài. Môi mở vừa phải, thân lưỡi hơi nâng nhẹ ở giữa khoang miệng, phát âm ơ ngân dài.'
WHERE symbol = 'ɜː';
UPDATE ipa_phonemes
SET name_vi = 'Âm o dài',
    audio_male_url = '/audio/ipa/us/p08.wav',
    audio_female_url = '/audio/ipa/uk/p08.mp3',
    pronunciation_tip_vi = 'Nguyên âm dài. Hàm hạ thấp, môi tròn và nhô ra phía trước, phát âm o sâu trong cổ họng.'
WHERE symbol = 'ɔː';
UPDATE ipa_phonemes
SET name_vi = 'Âm a bẹt (a bướm)',
    audio_male_url = '/audio/ipa/us/p09.wav',
    audio_female_url = '/audio/ipa/uk/p09.mp3',
    pronunciation_tip_vi = 'Nguyên âm bẹt. Miệng mở rộng tối đa theo cả chiều dọc và ngang, cuống lưỡi hạ thấp, khóe miệng căng.'
WHERE symbol = 'æ';
UPDATE ipa_phonemes
SET name_vi = 'Âm á ngắn',
    audio_male_url = '/audio/ipa/us/p10.wav',
    audio_female_url = '/audio/ipa/uk/p10.mp3',
    pronunciation_tip_vi = 'Nguyên âm ngắn. Miệng mở vừa phải, hàm dưới hạ nhẹ, phát âm tương tự chữ "á" dứt khoát.'
WHERE symbol = 'ʌ';
UPDATE ipa_phonemes
SET name_vi = 'Âm a dài',
    audio_male_url = '/audio/ipa/us/p11.wav',
    audio_female_url = '/audio/ipa/uk/p11.mp3',
    pronunciation_tip_vi = 'Nguyên âm dài. Miệng mở rộng, hạ quai hàm tối đa, lưỡi hạ thấp phẳng, phát âm sâu trong cổ.'
WHERE symbol = 'ɑː';
UPDATE ipa_phonemes
SET name_vi = 'Âm o ngắn',
    audio_male_url = '/audio/ipa/us/p12.wav',
    audio_female_url = '/audio/ipa/uk/p12.mp3',
    pronunciation_tip_vi = 'Nguyên âm ngắn. Miệng mở hơi tròn, môi hơi dẩu nhẹ về trước, phát âm ngắn dứt khoát.'
WHERE symbol = 'ɒ';
UPDATE ipa_phonemes
SET name_vi = 'Âm ia',
    audio_male_url = '/audio/ipa/us/p13.wav',
    audio_female_url = '/audio/ipa/uk/p13.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Chuyển từ âm /ɪ/ ngắn rồi lướt nhẹ sang âm Schwa /ə/.'
WHERE symbol = 'ɪə';
UPDATE ipa_phonemes
SET name_vi = 'Âm ei (ê-i)',
    audio_male_url = '/audio/ipa/us/p14.wav',
    audio_female_url = '/audio/ipa/uk/p14.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Bắt đầu từ âm /e/ rồi khép dần khóe miệng lướt sang âm /ɪ/.'
WHERE symbol = 'eɪ';
UPDATE ipa_phonemes
SET name_vi = 'Âm ua',
    audio_male_url = '/audio/ipa/us/p15.wav',
    audio_female_url = '/audio/ipa/uk/p15.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Bắt đầu từ âm /ʊ/ môi hơi tròn rồi mở nhẹ miệng sang âm /ə/.'
WHERE symbol = 'ʊə';
UPDATE ipa_phonemes
SET name_vi = 'Âm oi (o-i)',
    audio_male_url = '/audio/ipa/us/p16.wav',
    audio_female_url = '/audio/ipa/uk/p16.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Môi tròn ở âm /ɔː/ sau đó dẹt dần khóe miệng lướt sang âm /ɪ/.'
WHERE symbol = 'ɔɪ';
UPDATE ipa_phonemes
SET name_vi = 'Âm ou / âu',
    audio_male_url = '/audio/ipa/us/p17.wav',
    audio_female_url = '/audio/ipa/uk/p17.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Môi mở tự nhiên ở âm /ə/ rồi khép dần và tròn môi lướt sang âm /ʊ/.'
WHERE symbol = 'əʊ';
UPDATE ipa_phonemes
SET name_vi = 'Âm e-ơ',
    audio_male_url = '/audio/ipa/us/p18.wav',
    audio_female_url = '/audio/ipa/uk/p18.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Mở miệng ở âm /e/ rồi thả lỏng lướt nhẹ sang âm Schwa /ə/.'
WHERE symbol = 'eə';
UPDATE ipa_phonemes
SET name_vi = 'Âm ai',
    audio_male_url = '/audio/ipa/us/p19.wav',
    audio_female_url = '/audio/ipa/uk/p19.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Miệng mở rộng thoải mái ở âm /a/ sau đó khép dần khóe miệng lướt sang /ɪ/.'
WHERE symbol = 'aɪ';
UPDATE ipa_phonemes
SET name_vi = 'Âm au / ao',
    audio_male_url = '/audio/ipa/us/p20.wav',
    audio_female_url = '/audio/ipa/uk/p20.wav',
    pronunciation_tip_vi = 'Nguyên âm đôi. Miệng mở rộng ở âm /a/ rồi thu nhỏ tròn môi lướt sang âm /ʊ/.'
WHERE symbol = 'aʊ';
UPDATE ipa_phonemes
SET name_vi = 'Âm p (bật hơi)',
    audio_male_url = '/audio/ipa/us/p21.wav',
    audio_female_url = '/audio/ipa/uk/p21.mp3',
    pronunciation_tip_vi = 'Phụ âm bật hơi vô thanh. Khép chặt hai môi chặn luồng khí rồi bật mạnh ra ngoài, dây thanh không rung.'
WHERE symbol = 'p';
UPDATE ipa_phonemes
SET name_vi = 'Âm b',
    audio_male_url = '/audio/ipa/us/p22.wav',
    audio_female_url = '/audio/ipa/uk/p22.mp3',
    pronunciation_tip_vi = 'Phụ âm hữu thanh. Khép hai môi chặn luồng khí rồi bật ra ngoài đồng thời làm rung dây thanh quản.'
WHERE symbol = 'b';
UPDATE ipa_phonemes
SET name_vi = 'Âm t (bật hơi)',
    audio_male_url = '/audio/ipa/us/p23.wav',
    audio_female_url = '/audio/ipa/uk/p23.mp3',
    pronunciation_tip_vi = 'Phụ âm bật hơi vô thanh. Đầu lưỡi chạm chân răng hàm trên, bật mạnh luồng khí dứt khoát.'
WHERE symbol = 't';
UPDATE ipa_phonemes
SET name_vi = 'Âm d',
    audio_male_url = '/audio/ipa/us/p24.wav',
    audio_female_url = '/audio/ipa/uk/p24.mp3',
    pronunciation_tip_vi = 'Phụ âm hữu thanh. Đầu lưỡi chạm chân răng trên, bật luồng hơi kết hợp rung dây thanh quản.'
WHERE symbol = 'd';
UPDATE ipa_phonemes
SET name_vi = 'Âm ch',
    audio_male_url = '/audio/ipa/us/p25.wav',
    audio_female_url = '/audio/ipa/uk/p25.wav',
    pronunciation_tip_vi = 'Phụ âm tắc xát vô thanh. Môi hơi chu tròn, đầu lưỡi chạm ngạc cứng rồi bật xát nhẹ, không rung thanh.'
WHERE symbol = 'tʃ';
UPDATE ipa_phonemes
SET name_vi = 'Âm j / dzh',
    audio_male_url = '/audio/ipa/us/p26.wav',
    audio_female_url = '/audio/ipa/uk/p26.wav',
    pronunciation_tip_vi = 'Phụ âm tắc xát hữu thanh. Khẩu hình chu môi giống âm /tʃ/ nhưng rung mạnh dây thanh quản.'
WHERE symbol = 'dʒ';
UPDATE ipa_phonemes
SET name_vi = 'Âm k (bật hơi)',
    audio_male_url = '/audio/ipa/us/p27.wav',
    audio_female_url = '/audio/ipa/uk/p27.mp3',
    pronunciation_tip_vi = 'Phụ âm vô thanh. Cuống lưỡi nâng lên chạm ngạc mềm chặn hơi rồi bật dứt khoát ra ngoài.'
WHERE symbol = 'k';
UPDATE ipa_phonemes
SET name_vi = 'Âm g',
    audio_male_url = '/audio/ipa/us/p28.wav',
    audio_female_url = '/audio/ipa/uk/p28.mp3',
    pronunciation_tip_vi = 'Phụ âm hữu thanh. Cuống lưỡi chạm ngạc mềm bật hơi có rung dây thanh quản rõ rệt.'
WHERE symbol = 'ɡ';
UPDATE ipa_phonemes
SET name_vi = 'Âm f (ph)',
    audio_male_url = '/audio/ipa/us/p29.wav',
    audio_female_url = '/audio/ipa/uk/p29.mp3',
    pronunciation_tip_vi = 'Phụ âm răng môi vô thanh. Răng trên chạm nhẹ môi dưới, đẩy luồng hơi xát qua kẽ răng.'
WHERE symbol = 'f';
UPDATE ipa_phonemes
SET name_vi = 'Âm v',
    audio_male_url = '/audio/ipa/us/p30.wav',
    audio_female_url = '/audio/ipa/uk/p30.mp3',
    pronunciation_tip_vi = 'Phụ âm răng môi hữu thanh. Răng trên chạm môi dưới, luồng hơi thoát ra kèm rung cổ họng.'
WHERE symbol = 'v';
UPDATE ipa_phonemes
SET name_vi = 'Âm th (thổi gió/không rung)',
    audio_male_url = '/audio/ipa/us/p31.wav',
    audio_female_url = '/audio/ipa/uk/p31.mp3',
    pronunciation_tip_vi = 'Phụ âm vô thanh. Đặt đầu lưỡi nhẹ giữa hai hàm răng, đẩy hơi qua kẽ răng, không rung cổ.'
WHERE symbol = 'θ';
UPDATE ipa_phonemes
SET name_vi = 'Âm th (rung lưỡi)',
    audio_male_url = '/audio/ipa/us/p32.wav',
    audio_female_url = '/audio/ipa/uk/p32.mp3',
    pronunciation_tip_vi = 'Phụ âm hữu thanh. Đầu lưỡi giữa hai hàm răng, đẩy luồng hơi kèm rung mạnh dây thanh quản.'
WHERE symbol = 'ð';
UPDATE ipa_phonemes
SET name_vi = 'Âm s (xì hơi nhẹ)',
    audio_male_url = '/audio/ipa/us/p33.wav',
    audio_female_url = '/audio/ipa/uk/p33.mp3',
    pronunciation_tip_vi = 'Phụ âm xát vô thanh. Khép nhẹ hai hàm răng, đầu lưỡi gần chân răng trên, đẩy luồng hơi xì nhẹ.'
WHERE symbol = 's';
UPDATE ipa_phonemes
SET name_vi = 'Âm z (rung)',
    audio_male_url = '/audio/ipa/us/p34.wav',
    audio_female_url = '/audio/ipa/uk/p34.mp3',
    pronunciation_tip_vi = 'Phụ âm xát hữu thanh. Vị trí môi răng tương tự âm /s/ nhưng rung rõ rệt dây thanh quản.'
WHERE symbol = 'z';
UPDATE ipa_phonemes
SET name_vi = 'Âm sh (nặng, chu môi)',
    audio_male_url = '/audio/ipa/us/p35.wav',
    audio_female_url = '/audio/ipa/uk/p35.mp3',
    pronunciation_tip_vi = 'Phụ âm vô thanh. Môi hơi chu tròn về trước, thân lưỡi nâng lên ngạc cứng, đẩy luồng hơi xì mạnh.'
WHERE symbol = 'ʃ';
UPDATE ipa_phonemes
SET name_vi = 'Âm zh (gi nhẹ/rung)',
    audio_male_url = '/audio/ipa/us/p36.wav',
    audio_female_url = '/audio/ipa/uk/p36.mp3',
    pronunciation_tip_vi = 'Phụ âm hữu thanh. Khẩu hình chu môi giống âm /ʃ/ nhưng phát ra âm rung dây thanh quản.'
WHERE symbol = 'ʒ';
UPDATE ipa_phonemes
SET name_vi = 'Âm m',
    audio_male_url = '/audio/ipa/us/p37.wav',
    audio_female_url = '/audio/ipa/uk/p37.mp3',
    pronunciation_tip_vi = 'Phụ âm mũi hữu thanh. Khép chặt hai môi, hạ ngạc mềm để luồng âm thanh thoát ra qua khoang mũi.'
WHERE symbol = 'm';
UPDATE ipa_phonemes
SET name_vi = 'Âm n',
    audio_male_url = '/audio/ipa/us/p38.wav',
    audio_female_url = '/audio/ipa/uk/p38.mp3',
    pronunciation_tip_vi = 'Phụ âm mũi hữu thanh. Đầu lưỡi chạm chân răng trên chặn miệng, đẩy luồng âm thanh rung lên mũi.'
WHERE symbol = 'n';
UPDATE ipa_phonemes
SET name_vi = 'Âm ng',
    audio_male_url = '/audio/ipa/us/p39.wav',
    audio_female_url = '/audio/ipa/uk/p39.mp3',
    pronunciation_tip_vi = 'Phụ âm mũi hữu thanh. Cuống lưỡi nâng lên chạm ngạc mềm, luồng âm thanh rung thoát ra qua đường mũi.'
WHERE symbol = 'ŋ';
UPDATE ipa_phonemes
SET name_vi = 'Âm h',
    audio_male_url = '/audio/ipa/us/p40.wav',
    audio_female_url = '/audio/ipa/uk/p40.mp3',
    pronunciation_tip_vi = 'Phụ âm thanh hầu vô thanh. Mở nhẹ miệng, thở ra luồng hơi ấm dứt khoát từ sâu trong lồng ngực.'
WHERE symbol = 'h';
UPDATE ipa_phonemes
SET name_vi = 'Âm l (uốn lưỡi)',
    audio_male_url = '/audio/ipa/us/p41.wav',
    audio_female_url = '/audio/ipa/uk/p41.mp3',
    pronunciation_tip_vi = 'Phụ âm bên hữu thanh. Đầu lưỡi đặt chắc vào chân răng hàm trên, luồng hơi thoát ra hai bên cạnh lưỡi.'
WHERE symbol = 'l';
UPDATE ipa_phonemes
SET name_vi = 'Âm r',
    audio_male_url = '/audio/ipa/us/p42.wav',
    audio_female_url = '/audio/ipa/uk/p42.mp3',
    pronunciation_tip_vi = 'Phụ âm tiếp cận hữu thanh. Đầu lưỡi uốn cong nhẹ về phía sau vòm miệng (không chạm), môi hơi tròn.'
WHERE symbol = 'r';
UPDATE ipa_phonemes
SET name_vi = 'Âm w (u-ơ)',
    audio_male_url = '/audio/ipa/us/p43.wav',
    audio_female_url = '/audio/ipa/uk/p43.wav',
    pronunciation_tip_vi = 'Bán nguyên âm hữu thanh. Tròn môi như âm /u:/ rồi nhanh chóng mở miệng chuyển sang nguyên âm tiếp theo.'
WHERE symbol = 'w';
UPDATE ipa_phonemes
SET name_vi = 'Âm y (d-i)',
    audio_male_url = '/audio/ipa/us/p44.wav',
    audio_female_url = '/audio/ipa/uk/p44.mp3',
    pronunciation_tip_vi = 'Bán nguyên âm hữu thanh. Thân lưỡi nâng cao như âm /i:/ rồi lướt nhanh sang nguyên âm kế tiếp.'
WHERE symbol = 'j';
