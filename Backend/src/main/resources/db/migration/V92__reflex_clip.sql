-- D-247 (FR-EX-04, FR-AI-03, FR-AI-04): Clip phản xạ ba bước. Chỉ nới CHECK, thêm bảng và dòng mới nên bản chạy cũ vẫn tương thích
-- (code cũ không ghi các giá trị mới). Bỏ và thêm CHECK trong một câu lệnh để không có lúc bảng thiếu ràng buộc.
ALTER TABLE questions
    DROP CONSTRAINT ck_questions_type_v13,
    ADD CONSTRAINT ck_questions_type_v14 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH', 'ORDER', 'PICK_IN_TEXT', 'FIX_ERROR', 'REWRITE',
        'WRITING', 'SPEAKING', 'SPEAKING_REFLEX', 'PRONOUNCE_WORD', 'REFLEX_CLIP'));

-- Job chấm một vòng viết (bước 1) và job chấm cả clip (bước 3)
ALTER TABLE ai_jobs
    DROP CONSTRAINT ck_ai_jobs_kind,
    ADD CONSTRAINT ck_ai_jobs_kind CHECK (kind IN
        ('WRITING_GRADE', 'SCAFFOLD_FOLLOWUP', 'SCAFFOLD_DRAFT', 'REWRITE_GRADE', 'SPEAKING_GRADE', 'REFLEX_SET_GRADE',
         'REFLEX_CLIP_WRITE_GRADE', 'REFLEX_CLIP_SPEAK_GRADE'));

-- Trọng số trừ lượt: mỗi vòng viết, cả clip ở bước 3 (spec mục 5); quản trị đổi được ở ai_task_weights
INSERT INTO ai_task_weights (code, weight) VALUES ('REFLEX_CLIP_WRITE', 1), ('REFLEX_CLIP_SPEAK', 1) ON CONFLICT (code) DO NOTHING;

-- Câu trả lời viết của bước 1: một dòng mỗi câu mỗi vòng. Kết quả chấm (level...) NULL khi job còn chạy;
-- job lỗi hẳn thì xóa các dòng của job đó để học viên nộp lại vòng.
CREATE TABLE reflex_clip_answers (
    id            bigserial PRIMARY KEY,
    attempt_id    bigint       NOT NULL REFERENCES student_exercise_attempts (id) ON DELETE CASCADE,
    question_id   bigint       NOT NULL REFERENCES questions (id),
    round         integer      NOT NULL CHECK (round >= 1),
    answer_text   text         NOT NULL,
    job_id        bigint       NOT NULL REFERENCES ai_jobs (id),
    level         varchar(10)  CHECK (level IN ('RIGHT', 'PARTIAL', 'WRONG')),
    serious_error boolean,
    passed        boolean,
    note          text,
    correction    text,
    created_at    timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reflex_clip_answers UNIQUE (attempt_id, question_id, round)
);
CREATE INDEX idx_reflex_clip_answers_job ON reflex_clip_answers (job_id);

-- Bước 2: câu đã tập nói xong (đo trên máy học viên, không có bản ghi)
CREATE TABLE reflex_clip_rehearsals (
    attempt_id  bigint NOT NULL REFERENCES student_exercise_attempts (id) ON DELETE CASCADE,
    question_id bigint NOT NULL REFERENCES questions (id),
    created_at  timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (attempt_id, question_id)
);
