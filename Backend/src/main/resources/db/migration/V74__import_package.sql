-- PR 7b (FR-ADM-02, D-195, D-204, D-205): gói nhập chuẩn, khóa ổn định, nhập lại cập nhật, hoàn tác cập nhật.
-- Chỉ thêm cột null được và bảng mới, không backfill, nên deploy rolling an toàn. Câu cũ chưa có khóa (xuất ở PR sau sẽ gán Q{id}).
ALTER TABLE questions ADD COLUMN external_key varchar(64);
ALTER TABLE question_groups ADD COLUMN external_key varchar(64);
-- NULL không đụng nhau trong unique của PostgreSQL nên nhiều dòng chưa có khóa vẫn cùng tồn tại.
ALTER TABLE questions ADD CONSTRAINT uq_questions_bank_key UNIQUE (bank_id, external_key);
ALTER TABLE question_groups ADD CONSTRAINT uq_question_groups_bank_key UNIQUE (bank_id, external_key);

ALTER TABLE question_groups ADD COLUMN import_batch_id bigint REFERENCES import_batches (id);
CREATE INDEX idx_question_groups_import_batch ON question_groups (import_batch_id);

ALTER TABLE import_batches DROP CONSTRAINT import_batches_source_check;
ALTER TABLE import_batches ADD CONSTRAINT import_batches_source_check CHECK (source IN ('PASTE', 'EXCEL', 'JSON'));
-- question_count = số câu tạo + cập nhật; số tạo = question_count - updated_count.
ALTER TABLE import_batches ADD COLUMN updated_count integer NOT NULL DEFAULT 0;

-- Ảnh chụp bản trước lô của câu/nhóm được cập nhật, để hoàn tác khôi phục (D-205).
CREATE TABLE import_batch_snapshots (
    batch_id  bigint      NOT NULL REFERENCES import_batches (id) ON DELETE CASCADE,
    entity    varchar(10) NOT NULL CHECK (entity IN ('QUESTION', 'GROUP')),
    entity_id bigint      NOT NULL,
    before    jsonb       NOT NULL,
    PRIMARY KEY (batch_id, entity, entity_id)
);
