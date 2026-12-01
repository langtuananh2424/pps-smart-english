-- DỮ LIỆU DEMO KHÓA BEGIN HOÀN CHỈNH (chỉ nạp khi bật db/demo). Idempotent.
-- Bổ sung ảnh bìa khóa học, video phản xạ cho 4 topic, bài tập L2 (kèm ảnh sơ đồ) và bài thi cuối khóa Begin.
DO $$
DECLARE
    uploader_id bigint;
    cover_id    bigint;
    map_id      bigint;
    sched_id    bigint;
    begin_cid   bigint;
    l1_id       bigint;
    l2_id       bigint;
    t3_id       bigint;
    t4_id       bigint;
    bid         bigint;
    qid         bigint;
    exam_bid    bigint;
BEGIN
    SELECT id INTO begin_cid FROM courses WHERE slug = 'begin';
    IF begin_cid IS NULL THEN
        RETURN;
    END IF;

    INSERT INTO users (email, status) VALUES ('curriculum-media@demo.invalid', 'LOCKED')
    ON CONFLICT (email) DO NOTHING;
    SELECT id INTO uploader_id FROM users WHERE email = 'curriculum-media@demo.invalid';

    INSERT INTO media_assets (kind, status, storage_key, mime, size_bytes, width, height, uploaded_by)
    VALUES
        ('IMAGE', 'READY', 'demo/begin/course-begin-cover.webp', 'image/webp', 27906, 960, 540, uploader_id),
        ('IMAGE', 'READY', 'demo/begin/city-map.webp',           'image/webp', 23282, 960, 540, uploader_id),
        ('IMAGE', 'READY', 'demo/begin/daily-schedule.webp',     'image/webp', 27864, 960, 540, uploader_id)
    ON CONFLICT (storage_key) DO NOTHING;

    SELECT id INTO cover_id FROM media_assets WHERE storage_key = 'demo/begin/course-begin-cover.webp';
    SELECT id INTO map_id   FROM media_assets WHERE storage_key = 'demo/begin/city-map.webp';
    SELECT id INTO sched_id FROM media_assets WHERE storage_key = 'demo/begin/daily-schedule.webp';

    UPDATE courses
    SET description         = 'Xây nền tảng tiếng Anh từ con số 0 lên band 3.0: giao tiếp cơ bản, từ nối và 8 yếu tố ngữ pháp cốt lõi.',
        thumbnail_asset_id  = cover_id,
        exam_unlock_percent = 80,
        exam_retakes        = 2,
        updated_at          = CURRENT_TIMESTAMP
    WHERE id = begin_cid;

    SELECT id INTO l1_id FROM course_levels WHERE course_id = begin_cid AND code = 'L1';
    SELECT id INTO l2_id FROM course_levels WHERE course_id = begin_cid AND code = 'L2';

    UPDATE course_levels SET title = 'Nền tảng giao tiếp & Câu đơn', updated_at = CURRENT_TIMESTAMP WHERE id = l1_id;
    UPDATE course_levels SET title = 'Hỏi đường, Thời gian & Thói quen', updated_at = CURRENT_TIMESTAMP WHERE id = l2_id;

    SELECT id INTO t3_id FROM topics WHERE level_id = l2_id AND sort_order = 1;
    SELECT id INTO t4_id FROM topics WHERE level_id = l2_id AND sort_order = 2;

    UPDATE topics SET title = 'Nơi ở và chỉ đường', skill = 'LISTENING', updated_at = CURRENT_TIMESTAMP WHERE id = t3_id;
    UPDATE topics SET title = 'Giờ giấc và thói quen hằng ngày', skill = 'READING', updated_at = CURRENT_TIMESTAMP WHERE id = t4_id;

    -- Hoàn thiện video cho các bài REFLEX_VIDEO còn trống ở Begin
    UPDATE lessons SET title = 'Phản xạ: Hỏi thăm & giới thiệu bản thân', video_source = 'STORAGE',
        video_ref = 'demo/pps-curriculum/travel-reflex.mp4', duration_sec = 39, updated_at = CURRENT_TIMESTAMP
    WHERE topic_id IN (SELECT id FROM topics WHERE level_id = l1_id AND sort_order = 1)
      AND type = 'REFLEX_VIDEO' AND video_ref IS NULL;

    UPDATE lessons SET title = 'Phản xạ: Hỏi mượn đồ và xin phép trong lớp', video_source = 'STORAGE',
        video_ref = 'demo/pps-curriculum/travel-connectives.mp4', duration_sec = 28, updated_at = CURRENT_TIMESTAMP
    WHERE topic_id IN (SELECT id FROM topics WHERE level_id = l1_id AND sort_order = 2)
      AND type = 'REFLEX_VIDEO' AND video_ref IS NULL;

    UPDATE lessons SET title = 'Phản xạ: Nghe và hỏi đường tới trạm xe buýt', video_source = 'STORAGE',
        video_ref = 'demo/pps-curriculum/station-listening.mp4', duration_sec = 29, updated_at = CURRENT_TIMESTAMP
    WHERE topic_id = t3_id AND type = 'REFLEX_VIDEO' AND video_ref IS NULL;

    UPDATE lessons SET title = 'Phản xạ: Kể về một ngày điển hình', video_source = 'STORAGE',
        video_ref = 'demo/pps-curriculum/travel-reflex.mp4', duration_sec = 39, updated_at = CURRENT_TIMESTAMP
    WHERE topic_id = t4_id AND type = 'REFLEX_VIDEO' AND video_ref IS NULL;

    -- Bài tập Topic 3 (Nơi ở và chỉ đường) kèm ảnh sơ đồ khu phố
    IF t3_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM question_banks WHERE topic_id = t3_id AND title = 'Luyện tập – Nơi ở và chỉ đường') THEN
        INSERT INTO question_banks (topic_id, lesson_id, title, is_trial, status)
        VALUES (t3_id, (SELECT id FROM lessons WHERE topic_id = t3_id AND sort_order = 1 LIMIT 1),
                'Luyện tập – Nơi ở và chỉ đường', FALSE, 'PUBLISHED')
        RETURNING id INTO bid;

        INSERT INTO questions (bank_id, type, instruction, prompt, explanation, sort_order)
        VALUES (bid, 'CONNECTIVE_MCQ', 'Quan sát bản đồ Oak Street và chọn đáp án đúng.',
                'Where is the Sunny Coffee Shop located?',
                'Trên bản đồ, Sunny Coffee Shop nằm đối diện (opposite) City Library ở góc đông bắc.', 1)
        RETURNING id INTO qid;
        INSERT INTO question_choices (question_id, label, content, is_correct, explanation) VALUES
            (qid, 'A', 'Opposite the City Library', TRUE, 'Đúng: hai địa điểm đối diện nhau qua Main Road.'),
            (qid, 'B', 'Next to the Central Bus Stop', FALSE, 'Central Bus Stop nằm ở phía nam Oak Street.'),
            (qid, 'C', 'Behind the Post Office', FALSE, 'Post Office nằm đối diện qua Oak Street.');
        INSERT INTO question_media (question_id, asset_id, role, display_size, alt_text, sort_order)
        VALUES (qid, map_id, 'DIAGRAM', 'LG', 'Bản đồ khu phố Oak Street', 0);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'CONNECTIVE_MATCH', 'Ghép hai vế để chỉ đường hoàn chỉnh.',
                '{"left":[{"id":"l1","text":"Turn left at the corner"},{"id":"l2","text":"The bus stop is near"},{"id":"l3","text":"Walk along Oak Street"}],
                  "right":[{"id":"r2","text":"the park entrance."},{"id":"r3","text":"until you see the post office."},{"id":"r1","text":"onto Main Road."}]}',
                '{"pairs":{"l1":"r1","l2":"r2","l3":"r3"}}',
                'turn left onto..., near the park, walk along ... until ...', 2);

        INSERT INTO questions (bank_id, type, instruction, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'CONNECTIVE_CLOZE', 'Điền từ nối thích hợp vào chỗ trống.', 'Hoàn thành câu chỉ đường.',
                '{"text":"Go straight ahead, {b1} turn right at the traffic lights {b2} the library is on your left.","blanks":["b1","b2"],"labels":{"b1":"Từ nối trình tự","b2":"Từ nối kết quả"}}',
                '{"blanks":{"b1":["then","and"],"b2":["and","so"]}}',
                '"then/and" nối bước tiếp theo, "and/so" nối kết quả nhìn thấy thư viện.', 3);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'GRAMMAR_SPOT_FIX', 'Tìm và sửa lỗi giới từ chỉ nơi chốn.',
                '{"tokens":["The","post","office","is","in","the","corner","of","Oak","Street","."]}',
                '{"position":4,"corrections":["at","on"]}',
                'Góc đường dùng "at the corner" hoặc "on the corner", không dùng "in".', 4);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'GRAMMAR_BUILD', 'Sắp xếp thành câu hỏi đường lịch sự.',
                '{"blocks":[{"id":"b3","text":"to the"},{"id":"b1","text":"Could you"},{"id":"b4","text":"nearest bus stop?"},{"id":"b2","text":"tell me the way"}]}',
                '{"order":["b1","b2","b3","b4"]}',
                'Cấu trúc lịch sự: Could you tell me the way to the ...?', 5);
    END IF;

    -- Bài tập Topic 4 (Giờ giấc và thói quen hằng ngày) kèm ảnh lịch trình
    IF t4_id IS NOT NULL AND NOT EXISTS (SELECT 1 FROM question_banks WHERE topic_id = t4_id AND title = 'Luyện tập – Giờ giấc và thói quen') THEN
        INSERT INTO question_banks (topic_id, lesson_id, title, is_trial, status)
        VALUES (t4_id, (SELECT id FROM lessons WHERE topic_id = t4_id AND sort_order = 1 LIMIT 1),
                'Luyện tập – Giờ giấc và thói quen', FALSE, 'PUBLISHED')
        RETURNING id INTO bid;

        INSERT INTO questions (bank_id, type, instruction, prompt, explanation, sort_order)
        VALUES (bid, 'CONNECTIVE_MCQ', 'Xem lịch trình của Minh và chọn đáp án đúng.',
                'What does Minh usually do at 19:30?',
                'Theo lịch trình, lúc 19:30 Minh luyện nói 30 phút trên ứng dụng PPS.', 1)
        RETURNING id INTO qid;
        INSERT INTO question_choices (question_id, label, content, is_correct, explanation) VALUES
            (qid, 'A', 'He has breakfast at home.', FALSE, 'Ăn sáng lúc 07:00.'),
            (qid, 'B', 'He goes to English class.', FALSE, 'Đi học lúc 08:30.'),
            (qid, 'C', 'He practices speaking on the PPS app.', TRUE, 'Đúng: 19:30 là khung giờ luyện nói.');
        INSERT INTO question_media (question_id, asset_id, role, display_size, alt_text, sort_order)
        VALUES (qid, sched_id, 'DIAGRAM', 'LG', 'Lịch sinh hoạt trong ngày của Minh', 0);

        INSERT INTO questions (bank_id, type, instruction, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'CONNECTIVE_CLOZE', 'Điền giới từ/từ nối thời gian thích hợp.', 'Hoàn thành đoạn văn về thói quen.',
                '{"text":"Minh wakes up {b1} 7:00 a.m. {b2} breakfast, he takes the bus to class.","blanks":["b1","b2"],"labels":{"b1":"Giới từ giờ","b2":"Từ nối sau đó"}}',
                '{"blanks":{"b1":["at"],"b2":["After"]}}',
                'Dùng "at" trước giờ cụ thể và "After" trước danh từ chỉ bữa ăn.', 2);

        INSERT INTO questions (bank_id, type, instruction, prompt, payload, answer_key, explanation, sort_order)
        VALUES (bid, 'GRAMMAR_IDENTIFY', 'Chạm từ đầu rồi từ cuối của cụm trạng ngữ chỉ thời gian.',
                'Chọn cụm trạng ngữ chỉ thời gian trong câu.',
                '{"tokens":["Minh","studies","English","every","evening","."]}',
                '{"spans":[{"start":3,"end":4,"element":"ADVERBIAL"}]}',
                '"every evening" là cụm trạng ngữ chỉ tần suất/thời gian.', 3);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, sort_order)
        VALUES (bid, 'GRAMMAR_REWRITE', 'Viết lại câu dùng thì hiện tại đơn ở ngôi thứ ba số ít (chủ ngữ "She").',
                '{"sentence":"I go to bed at 10:30 p.m.","requiredElement":"SIMPLE_PRESENT"}',
                '{"acceptedAnswers":["She goes to bed at 10:30 p.m.","She goes to bed at 10:30 pm."]}',
                4);

        INSERT INTO questions (bank_id, type, prompt, payload, sort_order)
        VALUES (bid, 'WRITING', 'Hãy viết 4–5 câu giới thiệu thời gian biểu một ngày của bạn bằng tiếng Anh.',
                '{"task":"Write 4-5 sentences describing your daily routine (wake up, study/work, free time, bedtime).","requiredWords":50}',
                5);
    END IF;

    -- Bài thi cuối khóa Begin (mode = EXAM)
    SELECT exam_bank_id INTO exam_bid FROM courses WHERE id = begin_cid;
    IF exam_bid IS NULL AND t4_id IS NOT NULL THEN
        INSERT INTO question_banks (topic_id, title, is_trial, mode, time_limit_sec, status)
        VALUES (t4_id, 'Bài thi cuối khóa Begin (0.0 → 3.0)', FALSE, 'EXAM', 900, 'PUBLISHED')
        RETURNING id INTO exam_bid;

        INSERT INTO questions (bank_id, type, prompt, explanation, sort_order)
        VALUES (exam_bid, 'CONNECTIVE_MCQ', 'I am from Da Nang, ____ I live in Ho Chi Minh City now.',
                '"but" nối hai vế tương phản về quê quán và nơi ở hiện tại.', 1)
        RETURNING id INTO qid;
        INSERT INTO question_choices (question_id, label, content, is_correct) VALUES
            (qid, 'A', 'but', TRUE),
            (qid, 'B', 'because', FALSE),
            (qid, 'C', 'so', FALSE);

        INSERT INTO questions (bank_id, type, prompt, explanation, sort_order)
        VALUES (exam_bid, 'CONNECTIVE_MCQ', 'She takes the bus to school ____ it is cheap and convenient.',
                '"because" nêu lý do.', 2)
        RETURNING id INTO qid;
        INSERT INTO question_choices (question_id, label, content, is_correct) VALUES
            (qid, 'A', 'although', FALSE),
            (qid, 'B', 'because', TRUE),
            (qid, 'C', 'however', FALSE);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (exam_bid, 'CONNECTIVE_CLOZE', 'Điền từ nối thích hợp.',
                '{"text":"First, turn left at the corner. {b1}, walk past the park {b2} you will see the station.","blanks":["b1","b2"],"labels":{"b1":"Bước tiếp theo","b2":"Kết quả"}}',
                '{"blanks":{"b1":["Then","Next"],"b2":["and"]}}',
                'Dùng Then/Next cho bước tiếp theo và "and" để nối mệnh đề kết quả.', 3);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (exam_bid, 'GRAMMAR_SPOT_FIX', 'Tìm và sửa lỗi chia động từ.',
                '{"tokens":["My","sister","watch","English","videos","every","day","."]}',
                '{"position":2,"corrections":["watches"]}',
                'Chủ ngữ "My sister" số ít nên động từ thêm -es: "watches".', 4);

        INSERT INTO questions (bank_id, type, prompt, payload, answer_key, explanation, sort_order)
        VALUES (exam_bid, 'GRAMMAR_BUILD', 'Sắp xếp thành câu giới thiệu hoàn chỉnh.',
                '{"blocks":[{"id":"b2","text":"is Lan and"},{"id":"b1","text":"My name"},{"id":"b4","text":"a first-year student."},{"id":"b3","text":"I am"}]}',
                '{"order":["b1","b2","b3","b4"]}',
                'My name is Lan and I am a first-year student.', 5);

        INSERT INTO questions (bank_id, type, prompt, payload, sort_order)
        VALUES (exam_bid, 'WRITING', 'Viết một đoạn ngắn giới thiệu bản thân, nơi ở và thói quen hằng ngày của bạn.',
                '{"task":"Introduce yourself, where you live, and your daily routine in simple English.","requiredWords":60}',
                6);

        UPDATE courses SET exam_bank_id = exam_bid, updated_at = CURRENT_TIMESTAMP WHERE id = begin_cid;
    END IF;
END $$;
