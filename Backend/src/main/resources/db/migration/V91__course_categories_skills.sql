-- D-228: danh mục khóa do admin quản lý, độc lập với chương trình và loại khóa.
-- D-229 (mặc định D-247): kỹ năng luyện của khóa; khóa không có kỹ năng là khóa toàn diện.
-- Chỉ thêm bảng/cột cho phép null, code cũ vẫn chạy (deploy rolling).
CREATE TABLE course_categories (
    id         bigserial PRIMARY KEY,
    name       varchar(60) NOT NULL,
    sort_order integer     NOT NULL DEFAULT 0,
    created_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX uq_course_categories_name ON course_categories (lower(name));

-- Ba danh mục lấy từ ví dụ của D-228; admin sửa, xóa được
INSERT INTO course_categories (name, sort_order) VALUES ('Toàn diện', 1), ('Theo kỹ năng', 2), ('Bổ trợ', 3);

-- Null chỉ còn ở dữ liệu chèn thẳng; CMS luôn gán danh mục. Xóa danh mục đang dùng bị chặn (RESTRICT).
ALTER TABLE courses ADD COLUMN category_id bigint REFERENCES course_categories (id);
CREATE INDEX idx_courses_category ON courses (category_id);
UPDATE courses SET category_id = (SELECT id FROM course_categories WHERE name = 'Toàn diện');

CREATE TABLE course_skills (
    course_id bigint      NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    skill     varchar(20) NOT NULL CHECK (skill IN ('VOCABULARY', 'GRAMMAR', 'LISTENING', 'READING', 'WRITING', 'SPEAKING')),
    PRIMARY KEY (course_id, skill)
);
CREATE INDEX idx_course_skills_skill ON course_skills (skill);
