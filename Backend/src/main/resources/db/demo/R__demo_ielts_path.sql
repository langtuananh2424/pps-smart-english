-- FR-LMS-02, FR-EX-03/04. Tình huống và bản dịch tự soạn cho dữ liệu demo.
DO $$
DECLARE
    unit record;
    item record;
    topic_key bigint;
    lesson_key bigint;
    bank_key bigint;
    question_key bigint;
BEGIN
    FOR unit IN SELECT * FROM (VALUES
        ('begin', 'Chào bạn mới và giới thiệu bản thân', 'WR9_nsLyaEY', 230,
         ARRAY['name','student','meet'], ARRAY['tên','học sinh, sinh viên','gặp gỡ']),
        ('academic-english-1', 'Hẹn gặp và xác nhận thời gian', '91sCUUVTDV8', 300,
         ARRAY['appointment','available','cancel'], ARRAY['cuộc hẹn','rảnh, có thể gặp','hủy']),
        ('academic-english-2', 'So sánh hai cách đi lại', 'Fxi4uYmCrPo', 338,
         ARRAY['fare','commute','route'], ARRAY['giá vé','đi lại giữa nhà và nơi làm việc','tuyến đường']),
        ('pre-ielts', 'IELTS Reading – xác định bằng chứng', 'xPnkb2Gvnmg', 3855,
         ARRAY['claim','evidence','contradict'], ARRAY['lời khẳng định','bằng chứng','mâu thuẫn với']),
        ('ielts-foundation', 'IELTS Writing Task 1 – viết câu tổng quan', '-vJxxKAvbNg', 3858,
         ARRAY['increase','stable','peak'], ARRAY['sự gia tăng','ổn định','điểm cao nhất'])
    ) AS u(slug, title, video, seconds, words, meanings)
    LOOP
        SELECT t.id INTO STRICT topic_key FROM topics t
        JOIN course_levels lv ON lv.id = t.level_id JOIN courses c ON c.id = lv.course_id
        WHERE c.slug = unit.slug AND lv.code = 'L1' AND t.sort_order = 1 AND t.is_free_trial;

        SELECT id INTO lesson_key FROM lessons
        WHERE topic_id = topic_key AND video_source = 'YOUTUBE' AND video_ref = unit.video AND title = unit.title;
        IF lesson_key IS NULL THEN
            INSERT INTO lessons (topic_id, title, type, video_source, video_ref, duration_sec, sort_order, status)
            SELECT topic_key, unit.title, 'CONNECTIVE_VIDEO', 'YOUTUBE', unit.video, unit.seconds,
                   COALESCE(MIN(sort_order), 1) - 1, 'PUBLISHED' FROM lessons WHERE topic_id = topic_key
            RETURNING id INTO lesson_key;
        END IF;
        IF EXISTS (SELECT 1 FROM question_banks WHERE lesson_id = lesson_key AND title = 'Thực hành – ' || unit.title) THEN
            CONTINUE;
        END IF;
        INSERT INTO question_banks (topic_id, lesson_id, title, is_trial, status)
        VALUES (topic_key, lesson_key, 'Thực hành – ' || unit.title, TRUE, 'PUBLISHED') RETURNING id INTO bank_key;

        INSERT INTO questions (bank_id, type, sort_order, prompt, payload, answer_key, explanation)
        VALUES (bank_key, 'CONNECTIVE_MATCH', 1, 'Ghép mỗi từ với nghĩa phù hợp trong bài.',
            jsonb_build_object(
                'left', (SELECT jsonb_agg(jsonb_build_object('id', 'l' || n, 'text', unit.words[n]) ORDER BY n)
                         FROM generate_series(1, 3) AS n),
                'right', (SELECT jsonb_agg(jsonb_build_object('id', 'r' || n, 'text', unit.meanings[n]) ORDER BY n % 3)
                          FROM generate_series(1, 3) AS n)),
            '{"pairs":{"l1":"r1","l2":"r2","l3":"r3"}}',
            (SELECT string_agg(unit.words[n] || ' = ' || unit.meanings[n], ' · ' ORDER BY n)
             FROM generate_series(1, 3) AS n));

        INSERT INTO bank_faqs (bank_id, sort_order, question, answer)
        SELECT bank_key, n, 'Tra nghĩa và nghe phát âm của “' || unit.words[n] || '” ở đâu?',
               'Cambridge Dictionary — https://dictionary.cambridge.org/dictionary/english/' || unit.words[n]
        FROM generate_series(1, 3) AS n;
        IF unit.slug IN ('pre-ielts', 'ielts-foundation') THEN
            INSERT INTO bank_faqs (bank_id, sort_order, question, answer)
            VALUES (bank_key, 4, 'Tìm bài mẫu chính thức và đáp án ở đâu?',
                    'IELTS Academic – sample test questions (Reading và Writing): https://ielts.org/take-a-test/preparation-resources/sample-test-questions/academic-test');
        END IF;

        FOR item IN SELECT * FROM (VALUES
            ('begin', 2, 'Hi! My ___ is Linh. What is yours?',
             ARRAY['meet','name','student'], 2, '“My name is …” dùng để giới thiệu tên. “Meet” là động từ, còn “my student” có nghĩa là học sinh của tôi.'),
            ('begin', 3, 'A new classmate says, “Hello, I am Mai.” How do you introduce yourself?',
             ARRAY['Nice to meet you, Mai. I am An.','See you tomorrow, Mai.','Yes, that is Mai.'], 1,
             'An chào Mai rồi nói tên mình. “See you tomorrow” dùng để tạm biệt, còn câu cuối chỉ xác nhận tên của Mai.'),
            ('academic-english-1', 2, 'I already have a dentist appointment at two. I am ___ after three.',
             ARRAY['closed','cancelled','available'], 3,
             'Sau ba giờ người nói rảnh nên dùng “available”. “Closed” thường mô tả địa điểm đóng cửa, “cancelled” mô tả sự kiện bị hủy.'),
            ('academic-english-1', 3, 'Sam: “Can we meet on Friday at ten?” Lee: “I work until noon. Could we meet at one instead?” What does Lee want to do?',
             ARRAY['Move the meeting to Friday afternoon.','Cancel the meeting entirely.','Keep the original time.'], 1,
             '“At one instead” đề xuất một giờ chiều thay cho mười giờ sáng. Lee vẫn muốn gặp vào thứ Sáu.'),
            ('academic-english-2', 2, 'A bus ticket costs £2. A train ticket costs £5. Which sentence compares the fares correctly?',
             ARRAY['The bus fare is £3 higher.','The bus fare is £3 lower.','Both fares are under £3.'], 2,
             '“Fare” là giá vé. Vé xe buýt rẻ hơn vé tàu £3, còn vé tàu vượt £3.'),
            ('academic-english-2', 3, 'The direct bus takes 40 minutes, but cycling takes 25. Which sentence keeps the same meaning?',
             ARRAY['Cycling takes as long as the bus.','Cycling takes 15 minutes longer than the bus.','Cycling saves 15 minutes compared with the bus.'], 3,
             'Lấy 40 trừ 25 được 15 phút. “Saves” diễn đạt thời gian tiết kiệm được khi đi xe đạp.'),
            ('pre-ielts', 2, 'Passage: The archive opens at nine every weekday. On Saturdays it opens at ten. Claim: The archive opens earlier on Saturdays than on Fridays.',
             ARRAY['True','False','Not Given'], 2,
             'Thứ Sáu thuộc nhóm weekday nên mở lúc chín giờ. Mười giờ thứ Bảy muộn hơn, trái với “earlier”.'),
            ('pre-ielts', 3, 'Passage: The archive opens at nine every weekday. On Saturdays it opens at ten. Claim: The archive receives more visitors on Saturdays than on Fridays.',
             ARRAY['True','False','Not Given'], 3,
             'Đoạn văn chỉ cho giờ mở cửa. Muốn xác nhận hoặc bác bỏ nhận định phải có thông tin so sánh số khách.'),
            ('ielts-foundation', 2, 'Library visits (thousands): East, 20 in 2020 and 32 in 2025. West, 18 in both years. Which overview best reflects both libraries?',
             ARRAY['Overall, visits to East increased, while visits to West were the same in the two years.','Overall, both libraries saw an increase in visits.','Overall, West overtook East by 2025.'], 1,
             'East tăng từ 20 lên 32 nghìn lượt, còn West ở mức 18 nghìn tại cả hai mốc. Hai phương án sau mô tả sai West.'),
            ('ielts-foundation', 3, 'Town A recorded 12,000 bus trips in January, 16,000 in February and 14,000 in March. Which detail could support a summary of the trend?',
             ARRAY['Trips rose steadily throughout the period.','Trips peaked in February before falling in March.','Trips fell to their lowest level in March.'], 2,
             'Tháng Hai cao nhất, sau đó giảm từ 16 xuống 14 nghìn. Tháng Một mới là mức thấp nhất.')
        ) AS q(slug, position, prompt, options, correct, feedback) WHERE q.slug = unit.slug
        LOOP
            INSERT INTO questions (bank_id, type, sort_order, instruction, prompt, explanation)
            VALUES (bank_key, 'CONNECTIVE_MCQ', item.position, 'Chọn một đáp án.', item.prompt, item.feedback)
            RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id, label, content, is_correct)
            SELECT question_key, chr(64 + n), item.options[n], n = item.correct
            FROM generate_series(1, 3) AS n;
        END LOOP;
    END LOOP;
END $$;
