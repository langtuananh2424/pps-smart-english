-- FR-LMS-02: chỉ thay bài giữ chỗ chưa có video trong năm khóa demo.
-- Giữ ID bài để các bộ câu hỏi và tiến độ hiện có vẫn tham chiếu đúng.
WITH curriculum(slug, level_no, topic_no, topic_title, skill, lesson_title, video, seconds) AS (
    VALUES
        ('begin', 1, 1, 'Chào hỏi và giới thiệu bản thân', 'SPEAKING', 'Tên và lời chào khi mới gặp', '1-U7o9xjWQc', 240),
        ('begin', 1, 2, 'Ngày đầu tại trung tâm tiếng Anh', 'GRAMMAR_VOCAB', 'Đồ dùng trong lớp', 'Z5PF-vJdUdc', 322),
        ('begin', 2, 1, 'Nơi ở và chỉ đường', 'LISTENING', 'Hỏi và nói mình đang ở đâu', 'lDaZB5BBw7M', 241),
        ('begin', 2, 2, 'Giờ giấc và thói quen', 'LISTENING', 'Hỏi và nói giờ', 'mO2Nwv2xSyQ', 301),
        ('academic-english-1', 1, 1, 'Sắp xếp cuộc hẹn', 'SPEAKING', 'Mời bạn và xác nhận lịch', 'A9lwBqNZEh8', 300),
        ('academic-english-1', 1, 2, 'Đọc bảng giờ tàu và mua vé', 'READING', 'Hỏi và chỉ đường', 'SHXPpsIJTb0', 237),
        ('academic-english-1', 2, 1, 'Đi du lịch và tham quan', 'LISTENING', 'Kể về chuyến đi', 'JgB6-RWnV9M', 302),
        ('academic-english-1', 2, 2, 'Kể lại việc đã xảy ra', 'GRAMMAR_VOCAB', 'Kể chuyện bằng thì quá khứ', '7BDjr0Oc6VM', 300),
        ('academic-english-2', 1, 1, 'So sánh các phương tiện đi lại', 'LISTENING', 'Ưu và nhược điểm khi sống ở thành phố', 'bGxdYW_6rjQ', 342),
        ('academic-english-2', 1, 2, 'Đi lại và sinh hoạt ở trường', 'READING', 'Nói về trường học', 'DjA3naFOTvc', 326),
        ('academic-english-2', 2, 1, 'Công việc và cuộc họp', 'SPEAKING', 'Thảo luận về cuộc họp', 'TL61VKkme14', 351),
        ('academic-english-2', 2, 2, 'Rác thải và tái chế', 'LISTENING', 'Nói về những thứ ta vứt đi', '3FP-RbqWB_s', 357),
        ('pre-ielts', 1, 1, 'Kiểm chứng nhận định trong IELTS Reading', 'READING', NULL, NULL, NULL),
        ('pre-ielts', 1, 2, 'Đọc báo cáo về dự án thư viện', 'READING', 'Nhận diện chi tiết và diễn đạt lại trong Reading', 'DrATVKQ9yNg', 208),
        ('pre-ielts', 2, 1, 'Luyện ghi chú trong IELTS Listening', 'LISTENING', 'Chuẩn bị IELTS Listening', 'I_3qJobgmFQ', 208),
        ('pre-ielts', 2, 2, 'Trả lời mạch lạc trong IELTS Speaking', 'SPEAKING', 'Phát triển độ trôi chảy và mạch lạc', '2SI0twnNEN8', 286),
        ('ielts-foundation', 1, 1, 'Đọc biểu đồ và tóm tắt xu hướng', 'WRITING', NULL, NULL, NULL),
        ('ielts-foundation', 1, 2, 'Viết lập luận về giao thông công cộng', 'WRITING', 'Phát triển lập luận trong Writing Task 2', 'dUJV_okEACo', 322),
        ('ielts-foundation', 2, 1, 'Nghe và chọn lọc chi tiết', 'LISTENING', 'Xác định từ khóa trong IELTS Listening', 'I_3qJobgmFQ', 208),
        ('ielts-foundation', 2, 2, 'Phát triển câu trả lời IELTS Speaking', 'SPEAKING', 'Kết nối các ý khi trả lời', '2SI0twnNEN8', 286)
), updated_topics AS (
    UPDATE topics t
    SET title = v.topic_title, skill = v.skill
    FROM curriculum v
    JOIN courses c ON c.slug = v.slug
    JOIN course_levels lv ON lv.course_id = c.id AND lv.code = 'L' || v.level_no
    WHERE t.level_id = lv.id AND t.sort_order = v.topic_no
        AND t.title IN ('Chủ đề ' || v.level_no || '.' || v.topic_no, v.topic_title)
    RETURNING t.id, v.level_no, v.topic_no, v.lesson_title, v.video, v.seconds
)
UPDATE lessons l
SET title = u.lesson_title, video_source = 'YOUTUBE', video_ref = u.video, duration_sec = u.seconds
FROM updated_topics u
WHERE l.topic_id = u.id AND l.sort_order = 1 AND l.video_ref IS NULL AND u.video IS NOT NULL
    AND l.title = 'Từ nối ' || u.level_no || '.' || u.topic_no;

-- Ẩn bài giữ chỗ chưa có video, chưa có bộ câu hỏi và chưa có tiến độ.
UPDATE lessons l SET status = 'DRAFT'
FROM topics t JOIN course_levels lv ON lv.id = t.level_id JOIN courses c ON c.id = lv.course_id
WHERE l.topic_id = t.id AND (
        (l.sort_order = 2 AND l.video_ref IS NULL
         AND l.title = 'Phản xạ ' || right(lv.code, 1) || '.' || t.sort_order)
        OR (lv.code = 'L1' AND t.sort_order = 1 AND l.sort_order = 1
            AND ((c.slug = 'pre-ielts' AND (
                    (l.video_ref IS NULL AND l.title = 'Từ nối 1.1')
                    OR (l.video_ref = 'xPnkb2Gvnmg' AND l.title = 'Phân biệt thông tin đúng, sai và không được nêu')))
                OR (c.slug = 'ielts-foundation' AND (
                    (l.video_ref IS NULL AND l.title = 'Từ nối 1.1')
                    OR (l.video_ref = '-vJxxKAvbNg' AND l.title = 'Viết tổng quan cho biểu đồ, bảng và sơ đồ'))))
            AND EXISTS (SELECT 1 FROM lessons existing WHERE existing.topic_id = t.id
                AND existing.sort_order = 0 AND existing.status = 'PUBLISHED' AND existing.video_ref IS NOT NULL))
    )
    AND lv.code IN ('L1', 'L2') AND t.sort_order IN (1, 2)
    AND c.slug IN ('begin', 'academic-english-1', 'academic-english-2', 'pre-ielts', 'ielts-foundation')
    AND NOT EXISTS (SELECT 1 FROM question_banks b WHERE b.lesson_id = l.id)
    AND NOT EXISTS (SELECT 1 FROM lesson_progress p WHERE p.lesson_id = l.id);
