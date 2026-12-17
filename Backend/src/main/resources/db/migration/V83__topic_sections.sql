-- FR-LMS-06 (D-226): topic chia thành các phần học có thứ tự. Chỉ thêm bảng/cột có mặc định, code cũ vẫn chạy (deploy rolling).
CREATE TABLE topic_sections (
    id         bigserial PRIMARY KEY,
    topic_id   bigint       NOT NULL REFERENCES topics (id),
    title      varchar(200) NOT NULL,
    skill      varchar(20)  CHECK (skill IN ('VOCABULARY', 'GRAMMAR', 'LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    sort_order integer      NOT NULL DEFAULT 0,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_topic_sections_topic ON topic_sections (topic_id);

-- Bài giảng và bộ bài tập dùng chung một dãy sort_order trong topic; section_id null = chưa xếp phần.
-- SET NULL: bộ đã đổi sang EXAM không còn là mục nhưng vẫn giữ section_id, không được chặn việc xóa phần
ALTER TABLE lessons ADD COLUMN section_id bigint REFERENCES topic_sections (id) ON DELETE SET NULL;
CREATE INDEX idx_lessons_section ON lessons (section_id);
ALTER TABLE question_banks ADD COLUMN section_id bigint REFERENCES topic_sections (id) ON DELETE SET NULL;
CREATE INDEX idx_question_banks_section ON question_banks (section_id);
ALTER TABLE question_banks ADD COLUMN sort_order integer NOT NULL DEFAULT 0;

-- Tăng mỗi lần lưu bố cục, để hai người lưu cùng lúc không ghi đè nhau
ALTER TABLE topics ADD COLUMN layout_version integer NOT NULL DEFAULT 0;
