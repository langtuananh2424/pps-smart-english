-- FR-AI-05 (D-236..D-238): chấm phát âm từng từ trên máy người dùng. Chỉ thêm cột null được, bảng mới và nới CHECK,
-- code cũ không đọc nên deploy rolling an toàn.

-- Chuỗi âm đích ARPAbet không dấu nhấn (39 âm của mô hình Charsiu), cách nhau một dấu cách, viết hoa.
-- NULL = chưa có cách phát âm (từ không có trong CMUdict) thì web ẩn nút micro. V85 điền cho dòng cũ.
ALTER TABLE lesson_glossary ADD COLUMN phones varchar(400);

-- Nguồn XP mới: mỗi lượt luyện phát âm (ref_id = id lượt nên unique (user, source, ref) vẫn chống cộng trùng).
DO $$
DECLARE
    old_check text;
BEGIN
    FOR old_check IN
        SELECT conname FROM pg_constraint
        WHERE conrelid = 'xp_events'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%EXERCISE_HIGH%'
    LOOP
        EXECUTE format('ALTER TABLE xp_events DROP CONSTRAINT %I', old_check);
    END LOOP;
END $$;
ALTER TABLE xp_events ADD CONSTRAINT ck_xp_events_source CHECK (source IN ('LESSON', 'EXERCISE', 'EXERCISE_HIGH', 'PRONUNCIATION'));

-- Từng lượt luyện. Điểm do máy khách tính (có thể bị giả mạo) nên chỉ để hiển thị, không quyết định XP (D-238).
CREATE TABLE word_pronunciation_attempts (
    id          bigserial PRIMARY KEY,
    user_id     bigint   NOT NULL REFERENCES users (id),
    glossary_id bigint   NOT NULL REFERENCES lesson_glossary (id) ON DELETE CASCADE,
    score       smallint NOT NULL CHECK (score BETWEEN 0 AND 100),
    created_at  timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_word_pron_attempts_user_glossary ON word_pronunciation_attempts (user_id, glossary_id);
-- Xóa mục glossary (hoặc cả bài) CASCADE theo glossary_id: cần chỉ mục riêng để không quét cả bảng
CREATE INDEX idx_word_pron_attempts_glossary ON word_pronunciation_attempts (glossary_id);

-- "Đã luyện từ này" và điểm cao nhất, cập nhật nguyên tử bằng một câu INSERT ... ON CONFLICT.
CREATE TABLE word_pronunciation_progress (
    user_id            bigint   NOT NULL REFERENCES users (id),
    glossary_id        bigint   NOT NULL REFERENCES lesson_glossary (id) ON DELETE CASCADE,
    best_score         smallint NOT NULL CHECK (best_score BETWEEN 0 AND 100),
    attempts           integer  NOT NULL CHECK (attempts > 0),
    first_practiced_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_practiced_at  timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, glossary_id)
);
CREATE INDEX idx_word_pron_progress_glossary ON word_pronunciation_progress (glossary_id);
