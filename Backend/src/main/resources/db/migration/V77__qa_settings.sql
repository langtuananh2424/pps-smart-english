-- #130 (FR-GOAL-01, FR-GOAL-03, US-204): Phòng Đào tạo sửa chữ của bộ Q&A gợi ý khóa và bảng quy đổi trình độ tự chọn sang band.
-- Mã câu trả lời giữ cố định nên câu trả lời đã lưu của học viên không đổi nghĩa. Chưa có dòng = dùng bản mặc định trong code
-- và app.suggestion.self-level-band. Bảng mới, không đụng bảng cũ, nên deploy rolling an toàn.
CREATE TABLE qa_settings (
    id              integer PRIMARY KEY CHECK (id = 1),
    content         jsonb  NOT NULL,
    self_level_band jsonb  NOT NULL,
    updated_by      bigint REFERENCES users (id),
    updated_at      timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
