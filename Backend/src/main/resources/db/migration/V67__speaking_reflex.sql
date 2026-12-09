-- FR-AI-03, FR-AI-04, D-183, D-197, D-198 (#28): luyện phản xạ nói. Chỉ nới CHECK và thêm cột/dòng mới nên bản chạy cũ vẫn tương thích.
DO $$
DECLARE
    old_check text;
BEGIN
    FOR old_check IN
        SELECT conname FROM pg_constraint
        WHERE conrelid = 'questions'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%GRAMMAR_BUILD%'
    LOOP
        EXECUTE format('ALTER TABLE questions DROP CONSTRAINT %I', old_check);
    END LOOP;
END $$;

ALTER TABLE questions ADD CONSTRAINT ck_questions_type_v7 CHECK (type IN (
    'CONNECTIVE_MCQ', 'CONNECTIVE_MATCH', 'CONNECTIVE_CLOZE', 'CONNECTIVE_REWRITE',
    'GRAMMAR_IDENTIFY', 'GRAMMAR_SPOT_FIX', 'GRAMMAR_BUILD', 'GRAMMAR_REWRITE', 'WRITING', 'SPEAKING',
    'CHOICE_MULTI', 'TRUE_FALSE', 'FILL_TEXT', 'WORD_BANK', 'MATCH_OPTIONS',
    'LETTER_ORDER', 'DICTATION', 'LISTEN_FORM', 'LISTEN_RECORD',
    'IELTS_TFNG', 'IELTS_YNNG', 'IELTS_MATCH_INFO', 'IELTS_MATCH_HEADINGS', 'IELTS_MATCH_FEATURES',
    'IELTS_MATCH_ENDINGS', 'IELTS_MATCHING', 'IELTS_SENTENCE', 'IELTS_SUMMARY', 'IELTS_SUMMARY_BANK',
    'IELTS_NOTE', 'IELTS_TABLE', 'IELTS_FLOWCHART', 'IELTS_FORM', 'IELTS_DIAGRAM', 'IELTS_MAP',
    'IELTS_SHORT', 'VIDEO_CONNECTIVE', 'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE', 'MCQ',
    'SPEAKING_REFLEX'));

-- Job chấm cả bộ phản xạ (một lần Cam chấm "đúng ý" khi nộp lượt)
ALTER TABLE ai_jobs DROP CONSTRAINT ck_ai_jobs_kind;
ALTER TABLE ai_jobs ADD CONSTRAINT ck_ai_jobs_kind CHECK (kind IN
    ('WRITING_GRADE', 'SCAFFOLD_FOLLOWUP', 'SCAFFOLD_DRAFT', 'REWRITE_GRADE', 'SPEAKING_GRADE', 'REFLEX_SET_GRADE'));

-- Trọng số trừ lượt của cả bộ (D-198 mục 1); quản trị đổi được ở ai_task_weights
INSERT INTO ai_task_weights (code, weight) VALUES ('REFLEX_SET', 1) ON CONFLICT (code) DO NOTHING;

-- Thời gian phản xạ do trình duyệt đo (ms); máy chủ chỉ lưu giá trị trong khoảng hợp lệ, ngoài khoảng là NULL (D-198 mục 4)
ALTER TABLE speaking_submissions ADD COLUMN reflex_ms integer;
