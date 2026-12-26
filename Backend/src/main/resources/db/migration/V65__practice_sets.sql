-- FR-EX-07, D-187: Đề luyện tập. Bộ câu hỏi purpose PRACTICE_SET: không topic, gắn nhiều khóa (và tùy chọn nhiều topic) để lọc,
-- không tính tiến độ Topic/Unit vì mọi truy vấn tiến độ lọc purpose = 'COURSE'.
-- Tương thích ngược: chỉ thêm cột null, bảng mới và nới CHECK.
ALTER TABLE question_banks DROP CONSTRAINT ck_question_banks_purpose;
ALTER TABLE question_banks ADD CONSTRAINT ck_question_banks_purpose CHECK (
    (purpose = 'COURSE' AND topic_id IS NOT NULL)
    OR (purpose = 'PLACEMENT' AND topic_id IS NULL AND mode = 'EXAM' AND time_limit_sec IS NOT NULL)
    OR (purpose = 'EXTRA' AND topic_id IS NULL AND mode = 'PRACTICE')
    OR (purpose = 'PRACTICE_SET' AND topic_id IS NULL));

ALTER TABLE question_banks ADD COLUMN description varchar(500);
ALTER TABLE question_banks ADD COLUMN skill varchar(20);
ALTER TABLE question_banks ADD COLUMN level varchar(5);
ALTER TABLE question_banks ADD COLUMN thumbnail_asset_id bigint REFERENCES media_assets (id);

CREATE TABLE practice_set_courses (
    bank_id   bigint NOT NULL REFERENCES question_banks (id) ON DELETE CASCADE,
    course_id bigint NOT NULL REFERENCES courses (id),
    PRIMARY KEY (bank_id, course_id)
);
CREATE INDEX idx_practice_set_courses_course ON practice_set_courses (course_id);

CREATE TABLE practice_set_topics (
    bank_id  bigint NOT NULL REFERENCES question_banks (id) ON DELETE CASCADE,
    topic_id bigint NOT NULL REFERENCES topics (id),
    PRIMARY KEY (bank_id, topic_id)
);
CREATE INDEX idx_practice_set_topics_topic ON practice_set_topics (topic_id);

-- Khóa học viên chọn khi bắt đầu lượt của đề luyện tập; dùng để trừ lượt AI đúng khóa.
ALTER TABLE student_exercise_attempts ADD COLUMN course_id bigint REFERENCES courses (id);
