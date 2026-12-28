-- D-267: bảng quy đổi band riêng của đề đầu vào IELTS. Tách bảng vì code cũ đọc và xóa toàn bộ placement_band_rules.
CREATE TABLE placement_bank_band_rules (
    id          bigserial PRIMARY KEY,
    -- CASCADE: xóa đề chưa có lượt làm không bị bảng riêng chặn
    bank_id     bigint        NOT NULL REFERENCES question_banks (id) ON DELETE CASCADE,
    skill       varchar(20)   NOT NULL CHECK (skill IN ('LISTENING', 'READING', 'GRAMMAR')),
    min_percent integer       NOT NULL CHECK (min_percent BETWEEN 0 AND 100),
    band        numeric(2, 1) NOT NULL CHECK (band BETWEEN 0 AND 9),
    CONSTRAINT uq_placement_bank_band_rules UNIQUE (bank_id, skill, min_percent)
);
