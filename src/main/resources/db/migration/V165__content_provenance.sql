-- Provenance for learning content beyond vocabulary (V164).
-- * content_sources.applies_to says which content each source backs, so the public sources page reads as
--   "what comes from where".
-- * Grammar points cite the CEFR-J Grammar Profile (ver. 20180315), which lists for each grammatical item its CEFR-J
--   level and the levels given by the British Council - EAQUALS Core Inventory and the English Grammar Profile.
--   reference_items copies the matching rows (ID, shorthand code, item, levels) so every level shown can be checked
--   against the dataset; the frameworks are cited for level alignment only, no text is copied from them.
--   Where the profile has no matching item, the point cites PROJECT_AUTHORED and reference_note says why.
-- * Exercises, placement questions and speaking scenarios were written by the app's own team (exercises with
--   origin AI by the AI generator, then reviewed); they cite PROJECT_AUTHORED or AI_ASSISTED, never an outside source.

ALTER TABLE content_sources ADD COLUMN IF NOT EXISTS applies_to VARCHAR(300);

UPDATE content_sources SET applies_to = 'Từ vựng: cấp độ CEFR, từ loại' WHERE code = 'CEFR_J';
UPDATE content_sources SET applies_to = 'Từ vựng C1–C2: cấp độ CEFR' WHERE code = 'OCTANOVE';
UPDATE content_sources SET applies_to = 'Từ vựng: nghĩa, câu ví dụ' WHERE code = 'WIKTIONARY';
UPDATE content_sources SET applies_to = 'Từ vựng: phiên âm IPA' WHERE code = 'IPA_DICT';
UPDATE content_sources SET applies_to = 'Âm thanh phát âm từ vựng, audio bài nghe và câu hỏi nghe xếp lớp'
WHERE code = 'AZURE_TTS';
UPDATE content_sources SET applies_to = 'Từ vựng và bài luyện kỹ năng do AI đề xuất, đã qua kiểm duyệt'
WHERE code = 'AI_ASSISTED';

INSERT INTO content_sources (code, name, url, license, attribution_text, sort_order, applies_to) VALUES
    ('CEFRJ_GRAMMAR', 'CEFR-J Grammar Profile (ver. 20180315)', 'https://github.com/openlanguageprofiles/olp-en-cefrj',
     'Miễn phí cho nghiên cứu và thương mại, bắt buộc trích dẫn',
     'The CEFR-J Grammar Profile Version 20180315. Copyright Tono Laboratory, Tokyo University of Foreign Studies. Retrieved via Open Language Profiles (github.com/openlanguageprofiles/olp-en-cefrj).',
     70, 'Ngữ pháp: đối chiếu cấp độ CEFR của từng chủ điểm'),
    ('CORE_INVENTORY', 'British Council – EAQUALS Core Inventory for General English',
     'https://www.eaquals.org/resources/the-core-inventory-for-general-english/',
     'Khung tham chiếu công bố công khai; chỉ đối chiếu cấp độ, không sao chép nội dung',
     'North, B., Ortega, A. & Sheehan, S. (2010). British Council – EAQUALS Core Inventory for General English. British Council/EAQUALS. Cấp độ trích theo cột Core Inventory của CEFR-J Grammar Profile.',
     80, 'Ngữ pháp: cấp độ tham chiếu'),
    ('EGP', 'English Grammar Profile (English Profile)', 'https://www.englishprofile.org/english-grammar-profile',
     'Khung tham chiếu trực tuyến miễn phí cho mục đích phi thương mại; chỉ đối chiếu cấp độ, không sao chép nội dung',
     'English Grammar Profile, English Profile Programme (Cambridge University Press & Assessment), dựa trên Cambridge Learner Corpus. Cấp độ trích theo cột EGP của CEFR-J Grammar Profile.',
     90, 'Ngữ pháp: cấp độ tham chiếu'),
    ('PROJECT_AUTHORED', 'Nội dung do đội ngũ ứng dụng biên soạn', NULL,
     'Nội dung của ứng dụng',
     'Bài đọc, bài nghe, bài ngữ pháp, câu hỏi kiểm tra xếp lớp và kịch bản luyện nói do đội ngũ ứng dụng tự biên soạn, kiểm tra đáp án và gắn cấp độ CEFR theo các khung tham chiếu ở trên trước khi xuất bản.',
     100, 'Bài luyện kỹ năng, câu hỏi xếp lớp, kịch bản luyện nói, tóm tắt ngữ pháp')
ON CONFLICT (code) DO NOTHING;

ALTER TABLE grammar_points
    ADD COLUMN IF NOT EXISTS reference_source VARCHAR(30),
    ADD COLUMN IF NOT EXISTS reference_items  JSONB,
    ADD COLUMN IF NOT EXISTS reference_note   VARCHAR(500);

ALTER TABLE grammar_points
    ADD CONSTRAINT fk_grammar_point_reference_source
        FOREIGN KEY (reference_source) REFERENCES content_sources (code);

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "58", "code": "TA.PRESENT.be.AFF", "item": "TENSE/ASPECT: PRESENT (BE)", "sentenceType": "AFF. DEC.", "cefrj": "A1.1", "coreInventory": "A1", "egp": "A1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'BE_PRESENT' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "59", "code": "TA.PRESENT.do.AFF", "item": "TENSE/ASPECT: PRESENT (lexical verbs)", "sentenceType": "AFF. DEC.", "cefrj": "A1.1", "coreInventory": "A1", "egp": "A1"}, {"id": "60", "code": "TA.PRESENT.does.AFF", "item": "TENSE/ASPECT: PRESENT (lexical verbs; third person & singular)", "sentenceType": "AFF. DEC.", "cefrj": "A1.1", "coreInventory": "A1", "egp": "A1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PRESENT_SIMPLE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "61", "code": "TA.PRPRG.AFF", "item": "TENSE/ASPECT: PRESENT PROGRESSIVE", "sentenceType": "AFF. DEC.", "cefrj": "A1.3", "coreInventory": "A1", "egp": "A1-C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PRESENT_CONTINUOUS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "13", "code": "DT.a.an", "item": "INDEFINITE ARTICLES", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1-B2", "egp": "A1"}, {"id": "14", "code": "DT.the", "item": "DEFINITE ARTICLES", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1-B1", "egp": "A1-A2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'ARTICLES' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'PROJECT_AUTHORED',
    reference_items = NULL,
    reference_note = 'CEFR-J Grammar Profile không có mục riêng cho danh từ số nhiều; cấp độ A1 do nhóm biên soạn xác định.'
WHERE code = 'NOUN_PLURALS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "6", "code": "PGEN", "item": "my/our/your/her/their (except for ''his'' and ''its'')", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1", "egp": "A1-C2"}, {"id": "7", "code": "PPO", "item": "me/us/him/her/them (except for ''you'' and ''it'')", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1", "egp": "A1"}, {"id": "22", "code": "PPOS.mine.etc", "item": "POSSESSIVE PRONOUNS (except for ''his'' and ''its'')", "sentenceType": null, "cefrj": "B1.2", "coreInventory": "A1-A2", "egp": "A2-C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PRONOUNS_POSSESSIVES' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "146", "code": "EX.there.AFF", "item": "there+be", "sentenceType": "AFF. DEC.", "cefrj": "A1.2", "coreInventory": "A1", "egp": "A1-B2"}, {"id": "15", "code": "DT.some.any", "item": "DETERMINERS: some/any", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1-A2", "egp": "A1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'THERE_IS_ARE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "58-2", "code": "TA.PRESENT.be.INT.AFF", "item": "TENSE/ASPECT: PRESENT (BE)", "sentenceType": "AFF. INT.", "cefrj": "A1.1", "coreInventory": "A1", "egp": "N/A"}, {"id": "59-2", "code": "TA.PRESENT.do.INT.AFF", "item": "TENSE/ASPECT: PRESENT (lexicalverbs)", "sentenceType": "AFF. INT.", "cefrj": "A1.2", "coreInventory": "A1", "egp": "N/A"}, {"id": "239", "code": "INT.what", "item": "WH- QUESTION: What ...?", "sentenceType": "AFF. INT./NEG. INT.", "cefrj": "A1.1", "coreInventory": "A1-B1", "egp": "A2-C1"}, {"id": "245", "code": "INT.where", "item": "WH- QUESTION: Where ...?", "sentenceType": "AFF. INT./NEG. INT.", "cefrj": "A1.3", "coreInventory": null, "egp": "A2-C1"}, {"id": "246", "code": "INT.how", "item": "WH- QUESTION: How ...?", "sentenceType": "AFF. INT./NEG. INT.", "cefrj": "A1.1", "coreInventory": null, "egp": "A2-C1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'QUESTION_FORMS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "64", "code": "TA.PAST.be.AFF", "item": "TENSE/ASPECT: PAST (BE)", "sentenceType": "AFF. DEC.", "cefrj": "A1.3", "coreInventory": "A1-C1", "egp": "A1"}, {"id": "65", "code": "TA.PAST.do.AFF", "item": "TENSE/ASPECT: PAST (lexical verbs)", "sentenceType": "AFF. DEC.", "cefrj": "A1.3", "coreInventory": "A1-C1", "egp": "A1-C1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PAST_SIMPLE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "66", "code": "TA.PASTPRG.AFF", "item": "TENSE/ASPECT: PAST PROGRESSIVE", "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "A2-C1", "egp": "A2-C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PAST_CONTINUOUS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "141", "code": "MD.will.AFF", "item": "MODAL/AUX: will", "sentenceType": "AFF. DEC.", "cefrj": "A2.2", "coreInventory": "A2-B2", "egp": "A1-C2"}, {"id": "122", "code": "MD.be_going_to.AFF", "item": "MODAL/AUX: be going to", "sentenceType": "AFF. DEC.", "cefrj": "A2.2", "coreInventory": "A1-B2", "egp": "A2, B1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'FUTURE_FORMS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "38", "code": "COMP.JJR.RBR.er", "item": "COMPARATIVE OF SUPERIORITY: -er", "sentenceType": null, "cefrj": "A1.3", "coreInventory": "A1-B1", "egp": "A2"}, {"id": "39", "code": "COMP.JJR.RBR.more", "item": "COMPARATIVE OF SUPERIORITY: more+ADJ/ADV", "sentenceType": null, "cefrj": "A2.2", "coreInventory": "A2-B1", "egp": "A2"}, {"id": "40", "code": "COMP.JJS.RBS.est", "item": "SUPERLATIVE OF SUPERIORITY: -est", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1-B1", "egp": "A2-C1"}, {"id": "41", "code": "COMP.JJS.RBS.most", "item": "SUPERLATIVE OF SUPERIORITY: most+ADJ/ADV", "sentenceType": null, "cefrj": "A2.1", "coreInventory": "A2-B1", "egp": "A2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'COMPARATIVES' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "15", "code": "DT.some.any", "item": "DETERMINERS: some/any", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "A1-A2", "egp": "A1"}, {"id": "18", "code": "QUANT.much", "item": "much UNCOUNTABLE NOUN", "sentenceType": null, "cefrj": "A2.2", "coreInventory": "A2", "egp": "A2-B2"}, {"id": "19", "code": "QUANT.little", "item": "little UNCOUNTABLE NOUN", "sentenceType": null, "cefrj": null, "coreInventory": "A2", "egp": "B1-B2"}, {"id": "20", "code": "QUANT.few", "item": "few PLURAL NOUN", "sentenceType": null, "cefrj": null, "coreInventory": "A2", "egp": "B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'COUNTABLE_UNCOUNTABLE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "123", "code": "MD.can.AFF", "item": "MODAL/AUX: can", "sentenceType": "AFF. DEC.", "cefrj": "A1.2", "coreInventory": "A1-A2", "egp": "A1-C2"}, {"id": "124", "code": "MD.could.AFF", "item": "MODAL/AUX: could", "sentenceType": "AFF. DEC.", "cefrj": "B1.1", "coreInventory": "A2", "egp": "A2-C2"}, {"id": "139", "code": "MD.should.AFF", "item": "MODAL/AUX: should", "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "A2", "egp": "A2-C1"}, {"id": "135", "code": "MD.must.AFF", "item": "MODAL/AUX: must", "sentenceType": null, "cefrj": "B1.1", "coreInventory": "A2-B1", "egp": "A2-C2"}, {"id": "127", "code": "MD.have_to.AFF", "item": "MODAL/AUX: have to", "sentenceType": "AFF. DEC.", "cefrj": "A2.2", "coreInventory": "A2-B1", "egp": "A2-C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'MODALS_BASIC' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "32", "code": "RB.FRQ", "item": "ADVERBS OF FREQUENCY: always/usually/often/frequently/occasionally/sometimes/rarely", "sentenceType": null, "cefrj": "A1.2", "coreInventory": "A1-B1", "egp": "A1"}]'::jsonb,
    reference_note = 'Hồ sơ chỉ có mục trạng từ tần suất; phần trạng từ cách thức do nhóm biên soạn xếp cấp độ.'
WHERE code = 'ADVERBS_FREQUENCY_MANNER' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "62", "code": "TA.PRPF.AFF", "item": "TENSE/ASPECT: PRESENT PERFECT", "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "A2-B1", "egp": "B1-B2, C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PRESENT_PERFECT' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "62", "code": "TA.PRPF.AFF", "item": "TENSE/ASPECT: PRESENT PERFECT", "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "A2-B1", "egp": "B1-B2, C2"}, {"id": "65", "code": "TA.PAST.do.AFF", "item": "TENSE/ASPECT: PAST (lexical verbs)", "sentenceType": "AFF. DEC.", "cefrj": "A1.3", "coreInventory": "A1-C1", "egp": "A1-C1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PRESENT_PERFECT_VS_PAST' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "67", "code": "TA.PASTPF.AFF", "item": "TENSE/ASPECT: PAST PERFECT", "sentenceType": "AFF. DEC.", "cefrj": "B1.2", "coreInventory": "B1-C1", "egp": "B1-C2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PAST_PERFECT' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "156", "code": "CL.if", "item": "ADVERBIAL CLAUSE: if", "sentenceType": null, "cefrj": "A2.1", "coreInventory": "A2", "egp": "A2, C1"}]'::jsonb,
    reference_note = 'Hồ sơ không tách riêng câu điều kiện loại 1; đối chiếu với mệnh đề trạng ngữ if.'
WHERE code = 'CONDITIONAL_1' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "215", "code": "SUBJ.PAST.AFF", "item": "CONDITIONAL: SECOND", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": "B1.2", "coreInventory": "B1-C1", "egp": "A2-B1, B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'CONDITIONAL_2' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "73", "code": "PASS.PRESENT", "item": "PASSIVE: PRESENT", "sentenceType": "AFF. DEC.", "cefrj": "A1.2", "coreInventory": null, "egp": "A2-B2"}, {"id": "76", "code": "PASS.PAST.AFF", "item": "PASSIVE: PAST", "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "B1-C1", "egp": "A2-B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PASSIVE_VOICE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "172", "code": "PREL.who", "item": "NOMINATIVE RELATIVE PRONOUN: who", "sentenceType": null, "cefrj": "A1.3", "coreInventory": "B2", "egp": "A2-B2"}, {"id": "173", "code": "PREL.which", "item": "NOMINATIVE RELATIVE PRONOUN: which", "sentenceType": null, "cefrj": "B2.2", "coreInventory": "B2", "egp": "A2-B2"}, {"id": "174", "code": "PREL.that", "item": "NOMINATIVE RELATIVE PRONOUN:", "sentenceType": null, "cefrj": "A1.1", "coreInventory": "B2", "egp": "A2"}, {"id": "181", "code": "PREL.NR", "item": "RELATIVE PRONOUN: NONRESTRICTIVE", "sentenceType": null, "cefrj": "B1.1", "coreInventory": "B2", "egp": "A2-B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'RELATIVE_CLAUSES' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "200", "code": "INDSP.explain.report.say", "item": "INDIRECT SPEECH: SAY/EXPLAIN/REPORT", "sentenceType": null, "cefrj": "A2.2", "coreInventory": "B1-B2", "egp": "A1, B2"}, {"id": "201", "code": "INDSP.tell", "item": "INDIRECT SPEECH: TELL", "sentenceType": null, "cefrj": "B1.2", "coreInventory": "B1-B2", "egp": "A2-B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'REPORTED_SPEECH' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "101", "code": "TO.VV_to_do", "item": "VERB to DO", "sentenceType": null, "cefrj": "A1.2", "coreInventory": "A2", "egp": "A1-B2"}, {"id": "112", "code": "VG.VV_VG", "item": "VERB V-ING", "sentenceType": null, "cefrj": "A1.2", "coreInventory": "A1-A2", "egp": "B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'GERUNDS_INFINITIVES' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "70", "code": "TA.FUTPRG.AFF", "item": "TENSE/ASPECT: FUTURE", "sentenceType": "AFF. DEC.", "cefrj": "B2.1", "coreInventory": "B1-C1", "egp": "A2-C1"}, {"id": "71", "code": "TA.FUTPF.AFF", "item": "TENSE/ASPECT: FUTURE PERFECT", "sentenceType": "AFF. DEC.", "cefrj": null, "coreInventory": "B2-C1", "egp": "B2-C1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'FUTURE_CONTINUOUS_PERFECT' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "216", "code": "SUBJ.PASTPF.AFF", "item": "CONDITIONAL: THIRD", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": null, "coreInventory": "B1-C1", "egp": "C1"}]'::jsonb,
    reference_note = NULL
WHERE code = 'CONDITIONAL_3' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "215", "code": "SUBJ.PAST.AFF", "item": "CONDITIONAL: SECOND", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": "B1.2", "coreInventory": "B1-C1", "egp": "A2-B1, B2"}, {"id": "216", "code": "SUBJ.PASTPF.AFF", "item": "CONDITIONAL: THIRD", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": null, "coreInventory": "B1-C1", "egp": "C1"}]'::jsonb,
    reference_note = 'Hồ sơ không có mục riêng cho câu điều kiện hỗn hợp; đối chiếu với câu điều kiện loại 2 và loại 3.'
WHERE code = 'MIXED_CONDITIONALS' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "75", "code": "PASS.PRSPF.AFF", "item": "PASSIVE: PRESENT PERFECT", "sentenceType": "AFF. DEC.", "cefrj": "B2.1", "coreInventory": "B2-C1", "egp": "A2-B2"}, {"id": "82", "code": "PASS.MD.AFF", "item": "PASSIVE: AUX", "sentenceType": "AFF. DEC.", "cefrj": "B1.2", "coreInventory": "C1", "egp": "B2"}, {"id": "207", "code": "CAUS.have.get_NP_VN", "item": "HAVE/GET+NP+PAST PARTICIPLE", "sentenceType": "AFF. DEC./NEG. DEC.", "cefrj": "B2.2", "coreInventory": null, "egp": "B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'ADVANCED_PASSIVE_CAUSATIVE' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "135", "code": "MD.must.AFF", "item": "MODAL/AUX: must", "sentenceType": null, "cefrj": "B1.1", "coreInventory": "A2-B1", "egp": "A2-C2"}, {"id": "132", "code": "MD.might.AFF", "item": "MODAL/AUX: might", "sentenceType": null, "cefrj": "B1.1", "coreInventory": "A2-B1", "egp": "A2-C2"}, {"id": "145", "code": "MD.MD_PF.AFF", "item": "AUX+PERFECT", "sentenceType": "AFF. DEC.", "cefrj": "B2.1", "coreInventory": "B1", "egp": "B1-B2, C2"}]'::jsonb,
    reference_note = 'Hồ sơ phân loại theo dạng động từ khuyết thiếu, không theo nghĩa suy đoán.'
WHERE code = 'MODALS_DEDUCTION' AND content_scope = 'SYSTEM';

UPDATE grammar_points SET reference_source = 'CEFRJ_GRAMMAR',
    reference_items = '[{"id": "213", "code": "VG.P.AFF", "item": "PARTICIPIAL CONSTRUCTION: PRESENT PARTICIPLE", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": "B1.1", "coreInventory": null, "egp": "B2-C1"}, {"id": "214", "code": "VN.P.AFF", "item": "PARTICIPIAL CONSTRUCTION: PAST PARTICIPLE", "sentenceType": "(SUBORDINATE CLAUSE) AFF. DEC.", "cefrj": null, "coreInventory": null, "egp": "B1-B2"}]'::jsonb,
    reference_note = NULL
WHERE code = 'PARTICIPLE_CLAUSES' AND content_scope = 'SYSTEM';

