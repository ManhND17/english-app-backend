-- Starter skill exercises so students, teachers and the today plan have content before admins write their own:
-- one published reading and one published grammar exercise for each of A1, A2 and B1, and one listening exercise
-- left as DRAFT because it needs its audio (admin: "Sinh audio", then publish).
-- Every exercise passes ExerciseContentValidator (SkillPracticeSampleExercisesPostgresIntegrationTest).
-- They are ordinary MANUAL exercises: admins can edit (new version) or archive them like any other.

-- Reading A1 · Daily Life & Routines -------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, passage, estimated_minutes, status, origin,
                                 published_at, created_at, updated_at)
    VALUES ('READING', 'A1', 1, 'Lan''s busy morning',
            'Lan is a student. She lives with her parents in a small house in Da Nang. Every morning, she gets up '
            || 'at six o''clock. She washes her face and brushes her teeth. Then she eats breakfast with her family. '
            || 'She usually has bread and milk. At half past six, she rides her bike to school. Her school is not '
            || 'far from her house. Classes start at seven. Lan likes English and music, but she does not like math.',
            5, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "What time does Lan get up?"}',
        '[{"key":"A","text":"At five o''clock"},{"key":"B","text":"At six o''clock"},{"key":"C","text":"At half past six"},{"key":"D","text":"At seven o''clock"}]',
        'B', NULL, 'Đoạn văn viết: "Every morning, she gets up at six o''clock."'),
    (2, 'TRUE_FALSE_NG', '{"statement": "Lan lives in Hanoi."}', NULL,
        'FALSE', NULL, 'Lan sống ở Đà Nẵng: "She lives with her parents in a small house in Da Nang."'),
    (3, 'TRUE_FALSE_NG', '{"statement": "Lan has a younger brother."}', NULL,
        'NOT_GIVEN', NULL, 'Đoạn văn chỉ nói Lan sống với bố mẹ, không nhắc tới anh chị em.'),
    (4, 'FILL_BLANK', '{"sentence": "Lan goes to school by ___.", "hint": "(phương tiện)"}', NULL,
        'bike', '["bicycle"]', 'Đoạn văn viết: "she rides her bike to school".'),
    (5, 'MULTIPLE_CHOICE', '{"question": "Which subject does Lan NOT like?"}',
        '[{"key":"A","text":"English"},{"key":"B","text":"Music"},{"key":"C","text":"Math"},{"key":"D","text":"Art"}]',
        'C', NULL, 'Câu cuối: "Lan likes English and music, but she does not like math."'),
    (6, 'MATCHING',
        '{"left":[{"key":"1","text":"At six o''clock"},{"key":"2","text":"At half past six"},{"key":"3","text":"At seven o''clock"}],"right":[{"key":"a","text":"Classes start."},{"key":"b","text":"Lan gets up."},{"key":"c","text":"Lan rides to school."}]}',
        NULL, '1-b,2-c,3-a', NULL, 'Lan dậy lúc 6 giờ, đạp xe đi học lúc 6 giờ 30, và lớp học bắt đầu lúc 7 giờ.')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Reading A2 · Food & Dining ---------------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, passage, estimated_minutes, status, origin,
                                 published_at, created_at, updated_at)
    VALUES ('READING', 'A2', 3, 'A birthday dinner by the river',
            'Last Saturday, Minh''s family went to a small restaurant near the river to celebrate his grandmother''s '
            || 'birthday. The restaurant was famous for its seafood, so it was very busy. They waited for about '
            || 'twenty minutes before they got a table. Minh''s father ordered grilled fish, fried rice and a big bowl '
            || 'of crab soup. His grandmother wanted something soft, so she had rice porridge with chicken. The food '
            || 'was delicious, but the soup was a little too spicy for Minh''s little sister. After dinner, the waiter '
            || 'brought a small cake with candles, and everyone sang "Happy Birthday". The bill was more expensive '
            || 'than they expected, but nobody complained because it was a special evening.',
            6, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "Why did Minh''s family go to the restaurant?"}',
        '[{"key":"A","text":"It was Minh''s birthday."},{"key":"B","text":"They celebrated his grandmother''s birthday."},{"key":"C","text":"They wanted to try a new restaurant."},{"key":"D","text":"His father won a prize."}]',
        'B', NULL, 'Câu đầu: "... to celebrate his grandmother''s birthday."'),
    (2, 'TRUE_FALSE_NG', '{"statement": "The family got a table as soon as they arrived."}', NULL,
        'FALSE', NULL, 'Họ phải đợi khoảng hai mươi phút: "They waited for about twenty minutes before they got a table."'),
    (3, 'TRUE_FALSE_NG', '{"statement": "Minh''s grandmother had rice porridge with chicken."}', NULL,
        'TRUE', NULL, 'Đoạn văn viết: "she had rice porridge with chicken".'),
    (4, 'TRUE_FALSE_NG', '{"statement": "The restaurant is open every day of the week."}', NULL,
        'NOT_GIVEN', NULL, 'Đoạn văn không nói nhà hàng mở cửa những ngày nào.'),
    (5, 'FILL_BLANK', '{"sentence": "The crab soup was a little too ___ for Minh''s little sister."}', NULL,
        'spicy', '["hot"]', 'Đoạn văn viết: "the soup was a little too spicy for Minh''s little sister".'),
    (6, 'MULTIPLE_CHOICE', '{"question": "How did the family react to the bill?"}',
        '[{"key":"A","text":"They were angry."},{"key":"B","text":"Nobody complained."},{"key":"C","text":"They asked for a discount."},{"key":"D","text":"They did not pay."}]',
        'B', NULL, 'Hóa đơn đắt hơn dự kiến "but nobody complained because it was a special evening".')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Reading B1 · Office & Workplace ----------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, passage, estimated_minutes, status, origin,
                                 published_at, created_at, updated_at)
    VALUES ('READING', 'B1', 6, 'Working from home: one year later',
            'When her company first allowed employees to work from home, Thu was excited. She would no longer spend '
            || 'an hour in traffic every morning, and she could start work in comfortable clothes. For the first few '
            || 'months, everything went well. She finished her reports faster because there were fewer interruptions, '
            || 'and she had more time to cook healthy meals.' || E'\n\n'
            || 'However, after about half a year, Thu noticed some problems. She often kept working late into the '
            || 'evening because her laptop was always on the kitchen table. She also missed chatting with her '
            || 'colleagues during lunch, and online meetings sometimes felt long and tiring. Her manager said that '
            || 'communication in the team had become slower, especially when new projects started.' || E'\n\n'
            || 'Now Thu works in the office on Tuesdays and Thursdays and stays at home for the rest of the week. On '
            || 'office days, she plans meetings and discusses ideas with her team. At home, she focuses on tasks that '
            || 'need concentration. She has also set a clear rule: she closes her laptop at six o''clock. Thu believes '
            || 'this mix gives her the benefits of both ways of working.',
            8, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "What did Thu like most when she started working from home?"}',
        '[{"key":"A","text":"She earned more money."},{"key":"B","text":"She did not have to travel to work."},{"key":"C","text":"She met her colleagues more often."},{"key":"D","text":"Her manager gave her fewer tasks."}]',
        'B', NULL, 'Đoạn 1: cô không còn mất một tiếng kẹt xe mỗi sáng ("no longer spend an hour in traffic").'),
    (2, 'TRUE_FALSE_NG', '{"statement": "At first, Thu needed more time to finish her reports at home."}', NULL,
        'FALSE', NULL, 'Ngược lại: "She finished her reports faster because there were fewer interruptions."'),
    (3, 'TRUE_FALSE_NG', '{"statement": "Thu''s manager noticed that the team communicated more slowly."}', NULL,
        'TRUE', NULL, 'Đoạn 2: "communication in the team had become slower".'),
    (4, 'TRUE_FALSE_NG', '{"statement": "Thu''s company is planning to close its office."}', NULL,
        'NOT_GIVEN', NULL, 'Đoạn văn không nói gì về kế hoạch đóng cửa văn phòng.'),
    (5, 'FILL_BLANK', '{"sentence": "Thu now works in the office on Tuesdays and ___."}', NULL,
        'Thursdays', '["Thursday"]', 'Đoạn 3: "Thu works in the office on Tuesdays and Thursdays".'),
    (6, 'MATCHING',
        '{"left":[{"key":"1","text":"On office days"},{"key":"2","text":"On home days"},{"key":"3","text":"At six o''clock"}],"right":[{"key":"a","text":"She closes her laptop."},{"key":"b","text":"She plans meetings and discusses ideas."},{"key":"c","text":"She does tasks that need concentration."}]}',
        NULL, '1-b,2-c,3-a', NULL, 'Đoạn 3: ngày lên văn phòng thì họp và trao đổi ý tưởng, ngày ở nhà làm việc cần tập trung, 6 giờ thì gập máy.')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Grammar A1 · Present simple --------------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, grammar_point_id, title, passage, estimated_minutes, status,
                                 origin, published_at, created_at, updated_at)
    VALUES ('GRAMMAR', 'A1', (SELECT id FROM grammar_points WHERE code = 'PRESENT_SIMPLE'), 'Present simple: daily habits',
            'Thì hiện tại đơn diễn tả thói quen, lịch trình và sự thật. Với he/she/it, động từ thêm -s hoặc -es '
            || '(go → goes, watch → watches, study → studies). Câu phủ định và câu hỏi dùng do/does + động từ nguyên '
            || 'mẫu: She doesn''t like tea. Does he play football?',
            5, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "My brother ___ to school by bus every day."}',
        '[{"key":"A","text":"go"},{"key":"B","text":"goes"},{"key":"C","text":"going"},{"key":"D","text":"is go"}]',
        'B', NULL, 'Chủ ngữ "my brother" là ngôi thứ ba số ít nên go → goes.'),
    (2, 'FILL_BLANK', '{"sentence": "She ___ TV after dinner.", "hint": "(watch)"}', NULL,
        'watches', NULL, 'Động từ tận cùng -ch thêm -es: watch → watches.'),
    (3, 'FILL_BLANK', '{"sentence": "___ your father work in a hospital?", "hint": "(do)"}', NULL,
        'Does', NULL, 'Câu hỏi với chủ ngữ ngôi thứ ba số ít dùng Does + động từ nguyên mẫu.'),
    (4, 'ERROR_CORRECTION', '{"sentence": "He don''t like coffee."}', NULL,
        'doesn''t', '["does not"]', 'Với he/she/it, phủ định dùng doesn''t (does not), không dùng don''t.'),
    (5, 'ORDERING', '{"tokens": ["usually", "I", "at 6:30", "get up"]}', NULL,
        'I usually get up at 6:30', NULL, 'Trạng từ tần suất (usually) đứng trước động từ thường: I usually get up...'),
    (6, 'MULTIPLE_CHOICE', '{"question": "Water ___ at 100 degrees Celsius."}',
        '[{"key":"A","text":"boil"},{"key":"B","text":"boils"},{"key":"C","text":"is boiling"},{"key":"D","text":"boiled"}]',
        'B', NULL, 'Sự thật hiển nhiên dùng hiện tại đơn; "water" là ngôi thứ ba số ít nên boil → boils.')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Grammar A2 · Past simple -----------------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, grammar_point_id, title, passage, estimated_minutes, status,
                                 origin, published_at, created_at, updated_at)
    VALUES ('GRAMMAR', 'A2', (SELECT id FROM grammar_points WHERE code = 'PAST_SIMPLE'), 'Past simple: last weekend',
            'Thì quá khứ đơn diễn tả việc đã xảy ra và kết thúc trong quá khứ, thường đi với yesterday, last week, '
            || 'ago. Động từ có quy tắc thêm -ed (play → played); động từ bất quy tắc phải học thuộc (go → went, '
            || 'buy → bought). Phủ định và câu hỏi dùng did + động từ nguyên mẫu: I didn''t go. Did you see it?',
            5, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "We ___ to the beach last Sunday."}',
        '[{"key":"A","text":"go"},{"key":"B","text":"goes"},{"key":"C","text":"went"},{"key":"D","text":"have gone"}]',
        'C', NULL, '"Last Sunday" là mốc quá khứ nên dùng quá khứ đơn; go là động từ bất quy tắc: go → went.'),
    (2, 'FILL_BLANK', '{"sentence": "She ___ a new dress yesterday.", "hint": "(buy)"}', NULL,
        'bought', NULL, 'Buy là động từ bất quy tắc: buy → bought.'),
    (3, 'ERROR_CORRECTION', '{"sentence": "Did you saw the film last night?"}', NULL,
        'see', NULL, 'Sau did dùng động từ nguyên mẫu: Did you see...?'),
    (4, 'FILL_BLANK', '{"sentence": "They ___ their grandparents last month.", "hint": "(not / visit)"}', NULL,
        'didn''t visit', '["did not visit"]', 'Phủ định quá khứ đơn: didn''t (did not) + động từ nguyên mẫu.'),
    (5, 'ORDERING', '{"tokens": ["ago", "moved", "to Hanoi", "two years", "My family"]}', NULL,
        'My family moved to Hanoi two years ago', NULL, 'Trật tự câu: chủ ngữ + động từ + nơi chốn + thời gian (two years ago).'),
    (6, 'MULTIPLE_CHOICE', '{"question": "When ___ you start learning English?"}',
        '[{"key":"A","text":"do"},{"key":"B","text":"did"},{"key":"C","text":"were"},{"key":"D","text":"have"}]',
        'B', NULL, 'Hỏi về thời điểm trong quá khứ: When did + chủ ngữ + động từ nguyên mẫu?')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Grammar B1 · Present perfect -------------------------------------------------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, grammar_point_id, title, passage, estimated_minutes, status,
                                 origin, published_at, created_at, updated_at)
    VALUES ('GRAMMAR', 'B1', (SELECT id FROM grammar_points WHERE code = 'PRESENT_PERFECT'), 'Present perfect: experiences',
            'Thì hiện tại hoàn thành (have/has + V3) diễn tả trải nghiệm tính đến hiện tại (ever, never), việc vừa '
            || 'xảy ra (just, already, yet) và việc kéo dài tới nay (for + khoảng thời gian, since + mốc thời gian). '
            || 'Không dùng với mốc quá khứ cụ thể như yesterday hay in 2020: khi đó dùng quá khứ đơn.',
            6, 'PUBLISHED', 'MANUAL', now(), now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "___ you ever been to Japan?"}',
        '[{"key":"A","text":"Did"},{"key":"B","text":"Have"},{"key":"C","text":"Has"},{"key":"D","text":"Were"}]',
        'B', NULL, 'Hỏi về trải nghiệm dùng hiện tại hoàn thành; chủ ngữ "you" đi với have.'),
    (2, 'FILL_BLANK', '{"sentence": "She has ___ for this company since 2019.", "hint": "(work)"}', NULL,
        'worked', NULL, 'has + V3; work là động từ có quy tắc: worked.'),
    (3, 'ERROR_CORRECTION', '{"sentence": "I have seen that film yesterday."}', NULL,
        'saw', '["I saw"]', 'Có mốc quá khứ cụ thể (yesterday) nên dùng quá khứ đơn: I saw that film yesterday.'),
    (4, 'FILL_BLANK', '{"sentence": "We haven''t finished the project ___.", "hint": "(already / yet)"}', NULL,
        'yet', NULL, 'Câu phủ định dùng yet ở cuối câu; already dùng trong câu khẳng định.'),
    (5, 'ORDERING', '{"tokens": ["never", "I", "sushi", "have", "eaten"]}', NULL,
        'I have never eaten sushi', NULL, 'Never đứng giữa have và V3: I have never eaten...'),
    (6, 'MULTIPLE_CHOICE', '{"question": "They have lived here ___ ten years."}',
        '[{"key":"A","text":"since"},{"key":"B","text":"for"},{"key":"C","text":"ago"},{"key":"D","text":"during"}]',
        'B', NULL, '"Ten years" là một khoảng thời gian nên dùng for; since đi với mốc thời gian.')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);

-- Listening A2 · Travel & Exploration (DRAFT until its audio is generated) ------------------------------------
WITH exercise AS (
    INSERT INTO skill_exercises (skill, cefr_level, topic_id, title, transcript, estimated_minutes, status, origin,
                                 created_at, updated_at)
    VALUES ('LISTENING', 'A2', 4, 'Finding the bus to the old town',
            'A: Excuse me, could you help me? I''m looking for the bus to the old town.' || E'\n'
            || 'B: Of course. The bus to the old town leaves from stop number five.' || E'\n'
            || 'A: Where is stop number five?' || E'\n'
            || 'B: Go out of the station and turn left. Walk past the coffee shop, and you will see it next to the bank.' || E'\n'
            || 'A: How often does the bus come?' || E'\n'
            || 'B: Every fifteen minutes in the morning, but only every half an hour in the evening.' || E'\n'
            || 'A: And how much is a ticket?' || E'\n'
            || 'B: It''s twelve thousand dong. You can pay the driver, but you need small money.' || E'\n'
            || 'A: Great. How long does it take to get to the old town?' || E'\n'
            || 'B: About twenty-five minutes, if the traffic is not too bad.' || E'\n'
            || 'A: Thank you so much for your help.' || E'\n'
            || 'B: You''re welcome. Have a nice trip!',
            5, 'DRAFT', 'MANUAL', now(), now())
    RETURNING id
)
INSERT INTO skill_exercise_items (exercise_id, position, item_type, prompt, options, expected_answer,
                                  accepted_answers, explanation_vi)
SELECT exercise.id, item.position, item.item_type, item.prompt::jsonb, item.options::jsonb, item.expected_answer,
       item.accepted_answers::jsonb, item.explanation_vi
FROM exercise, (VALUES
    (1, 'MULTIPLE_CHOICE', '{"question": "Where does the bus to the old town leave from?"}',
        '[{"key":"A","text":"Stop number three"},{"key":"B","text":"Stop number five"},{"key":"C","text":"Stop number nine"},{"key":"D","text":"In front of the station"}]',
        'B', NULL, 'B nói: "The bus to the old town leaves from stop number five."'),
    (2, 'TRUE_FALSE_NG', '{"statement": "The bus stop is next to the bank."}', NULL,
        'TRUE', NULL, 'B nói: "you will see it next to the bank".'),
    (3, 'TRUE_FALSE_NG', '{"statement": "In the evening, the bus comes every fifteen minutes."}', NULL,
        'FALSE', NULL, 'Buổi tối xe chỉ đến mỗi nửa tiếng: "only every half an hour in the evening".'),
    (4, 'FILL_BLANK', '{"sentence": "A ticket costs twelve thousand ___."}', NULL,
        'dong', NULL, 'B nói: "It''s twelve thousand dong."'),
    (5, 'MULTIPLE_CHOICE', '{"question": "How long does the trip to the old town take?"}',
        '[{"key":"A","text":"About fifteen minutes"},{"key":"B","text":"About twenty-five minutes"},{"key":"C","text":"About half an hour"},{"key":"D","text":"About an hour"}]',
        'B', NULL, 'B nói: "About twenty-five minutes, if the traffic is not too bad."')
) AS item(position, item_type, prompt, options, expected_answer, accepted_answers, explanation_vi);
