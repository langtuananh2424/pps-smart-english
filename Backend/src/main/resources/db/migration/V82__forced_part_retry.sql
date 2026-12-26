-- D-210, D-224: lượt Luyện ép nộp theo từng part; danh sách câu của lượt nằm ở attempt_questions
ALTER TABLE student_exercise_attempts ADD COLUMN part_retry boolean NOT NULL DEFAULT false;
-- false với lượt theo part cho tới khi mọi câu hiệu lực của bộ đã có trong các lượt đã nộp; mọi truy vấn "đã nộp bài" dùng cột này
ALTER TABLE student_exercise_attempts ADD COLUMN completes_bank boolean NOT NULL DEFAULT true;
COMMENT ON COLUMN student_exercise_attempts.part_retry IS 'Lượt Luyện ép nộp theo part (D-210, D-224)';
COMMENT ON COLUMN student_exercise_attempts.completes_bank IS 'Lượt tính là đã nộp bài: lượt đầy đủ, hoặc lượt theo part làm xong mọi part (D-224)';
