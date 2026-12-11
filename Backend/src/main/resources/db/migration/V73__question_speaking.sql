-- D-202: gộp 5 kiểu nói vào SPEAKING có biến thể: LISTEN_RECORD -> AFTER_AUDIO, VIDEO_SHORT/CUE/DISCUSS/PICTURE -> biến thể cùng tên.
-- Chỉ đổi cột type và variant; payload, answer_key, answer_version giữ nguyên. Câu trả lời, bản ghi nói (speaking_submissions), job chấm
-- và bài giao không lưu tên kiểu của câu (reflexType trong job là chuỗi VIDEO_*, vẫn là tên biến thể) nên không đổi.
ALTER TABLE questions
    DROP CONSTRAINT ck_questions_type_v11,
    DROP CONSTRAINT ck_questions_variant;

-- Dừng nếu dữ liệu không đổi được mà giữ nghĩa:
--  * câu kiểu cũ đã có variant (kiểu cũ không có biến thể, biến thể mới sẽ đè lên);
--  * câu VIDEO_* có payload.at không phải số (mốc dừng của video).
DO $$
DECLARE
    bad bigint;
BEGIN
    SELECT q.id INTO bad FROM questions q
    WHERE q.type IN ('LISTEN_RECORD', 'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE') AND q.variant IS NOT NULL
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate speaking question %: legacy type already has a variant', bad;
    END IF;

    SELECT q.id INTO bad FROM questions q
    WHERE q.type IN ('VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE')
      AND jsonb_typeof(q.payload->'at') IS DISTINCT FROM 'number'
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate video reflex question %: payload.at is not a number', bad;
    END IF;
END $$;

-- SET đọc giá trị cũ của dòng nên variant lấy được tên kiểu trước khi type bị đổi.
UPDATE questions
SET variant = CASE type WHEN 'LISTEN_RECORD' THEN 'AFTER_AUDIO' ELSE type END,
    type = 'SPEAKING'
WHERE type IN ('LISTEN_RECORD', 'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE');

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_variant CHECK (variant IS NULL OR variant IN (
        'TF', 'TFNG', 'YNNG', 'DICTATION', 'SENTENCE', 'SUMMARY', 'NOTE', 'TABLE', 'FLOWCHART', 'FORM', 'DIAGRAM', 'SHORT',
        'MATCH_INFO', 'MATCH_HEADINGS', 'MATCH_FEATURES', 'MATCH_ENDINGS', 'MATCHING', 'MAP',
        'AFTER_AUDIO', 'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE')),
    ADD CONSTRAINT ck_questions_type_v12 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH', 'ORDER', 'PICK_IN_TEXT', 'FIX_ERROR', 'REWRITE',
        'WRITING', 'SPEAKING', 'SPEAKING_REFLEX'));
