-- D-240 (FR-AI-05): dạng câu "Đọc to từ" (PRONOUNCE_WORD) cho bộ luyện tập. Chỉ nới CHECK, không đổi dữ liệu:
-- code cũ không ghi dạng này nên deploy rolling an toàn. Bỏ và thêm trong một câu lệnh để không có lúc bảng thiếu ràng buộc.
ALTER TABLE questions
    DROP CONSTRAINT ck_questions_type_v12,
    ADD CONSTRAINT ck_questions_type_v13 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH', 'ORDER', 'PICK_IN_TEXT', 'FIX_ERROR', 'REWRITE',
        'WRITING', 'SPEAKING', 'SPEAKING_REFLEX', 'PRONOUNCE_WORD'));
