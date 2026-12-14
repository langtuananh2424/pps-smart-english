-- D-182: lớp Phần (Passage/Part) cho khung IELTS. Phần là một dòng question_groups; nhóm con trỏ lên bằng part_id (một cấp, cùng bộ).
ALTER TABLE question_groups ADD COLUMN part_id bigint REFERENCES question_groups (id);
-- Số lần nghe riêng của Phần; null = theo play_limit của bộ.
ALTER TABLE question_groups ADD COLUMN play_limit int;
ALTER TABLE question_groups ADD CONSTRAINT ck_question_groups_part_self CHECK (part_id IS NULL OR part_id <> id);
ALTER TABLE question_groups ADD CONSTRAINT ck_question_groups_play_limit CHECK (play_limit IS NULL OR play_limit > 0);
CREATE INDEX idx_question_groups_part ON question_groups (part_id); -- H2 không nhận partial index
