-- FR-AI-03, D-183, D-197 mục 5: bộ luyện phản xạ nói mẫu (6 câu, chỉ chữ, trình duyệt đọc câu hỏi bằng giọng của thiết bị).
-- Nội dung câu hỏi là dữ liệu thử, chưa phải nội dung chính thức. Chạy lặp không tạo trùng; không đụng bộ đã có.
DO $seed$
DECLARE
    set_title constant text := 'Phản xạ nói: làm quen';
    bank_key bigint;
    course_key bigint;
    prompt text;
    ord int := 0;
BEGIN
    SELECT id INTO course_key FROM courses WHERE slug = 'begin';
    IF course_key IS NULL OR EXISTS (SELECT 1 FROM question_banks WHERE purpose = 'PRACTICE_SET' AND title = set_title) THEN
        RETURN;
    END IF;
    INSERT INTO question_banks (title, description, status, mode, purpose, skill, level)
    VALUES (set_title, 'Nghe câu hỏi ngắn và trả lời ngay, không chuẩn bị.', 'PUBLISHED', 'PRACTICE', 'PRACTICE_SET', 'SPEAKING', 'A1')
    RETURNING id INTO bank_key;
    INSERT INTO practice_set_courses (bank_id, course_id) VALUES (bank_key, course_key);
    FOREACH prompt IN ARRAY ARRAY[
        'What is your name?',
        'Where do you live?',
        'What do you do in the morning?',
        'What is your favourite food?',
        'Who do you live with?',
        'What do you like to do at the weekend?'
    ] LOOP
        ord := ord + 1;
        INSERT INTO questions (bank_id, type, prompt, payload, sort_order)
        VALUES (bank_key, 'SPEAKING_REFLEX', prompt, jsonb_build_object('prompt', prompt, 'maxSeconds', 30), ord);
    END LOOP;
END $seed$;
