-- D-259: unit học viên đã mở được theo tiến độ thì giữ mở, kể cả khi unit trước có thêm nội dung.
CREATE TABLE unit_openings (
    user_id bigint NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    topic_id bigint NOT NULL REFERENCES topics (id) ON DELETE CASCADE,
    opened_at timestamptz NOT NULL DEFAULT current_timestamp,
    PRIMARY KEY (user_id, topic_id)
);

CREATE INDEX idx_unit_openings_topic ON unit_openings (topic_id);

-- Dữ liệu cũ của khóa tuần tự: unit đã học hoặc đã làm bài tự học thì giữ mở.
-- Unit từng được giáo viên mở sớm cho học viên (riêng hoặc cả lớp) bị loại vì mở sớm thu hồi được.
INSERT INTO unit_openings (user_id, topic_id)
SELECT s.user_id, s.topic_id
FROM (
    SELECT p.user_id, l.topic_id FROM lesson_progress p JOIN lessons l ON l.id = p.lesson_id
    UNION
    SELECT a.user_id, b.topic_id FROM student_exercise_attempts a JOIN question_banks b ON b.id = a.bank_id
    WHERE a.assignment_id IS NULL AND b.mode = 'PRACTICE' AND b.purpose = 'COURSE'
    UNION
    SELECT a.user_id, t.id FROM student_exercise_attempts a JOIN topics t ON t.chapter_test_bank_id = a.bank_id
    WHERE a.assignment_id IS NULL
) s
JOIN topics t ON t.id = s.topic_id
JOIN course_levels lv ON lv.id = t.level_id
JOIN courses c ON c.id = lv.course_id AND c.sequential
WHERE NOT EXISTS (
    SELECT 1 FROM unlock_overrides o
    WHERE o.topic_id = s.topic_id AND (o.user_id = s.user_id OR (o.user_id IS NULL AND EXISTS (
        SELECT 1 FROM class_members m WHERE m.class_id = o.class_id AND m.user_id = s.user_id))))
ON CONFLICT DO NOTHING;
