-- D-202: chuẩn hóa câu trắc nghiệm và Đúng/Sai, giữ nguyên điểm và phiên bản đáp án.
ALTER TABLE questions
    ADD COLUMN variant varchar(20),
    ADD COLUMN topic_tags varchar(20)[] NOT NULL DEFAULT '{}',
    DROP CONSTRAINT ck_questions_type_v7;

CREATE TEMP TABLE single_video_questions ON COMMIT DROP AS
SELECT id, to_jsonb(id) AS json_id FROM questions
WHERE type = 'VIDEO_CONNECTIVE' AND payload->'multiple' IS DISTINCT FROM 'true'::jsonb;

-- Câu chọn một giữ phần tử duy nhất của choiceIds cũ. Mảng rỗng là câu bỏ trống; hơn 1 phần tử thì cũ vốn sai nên thành null (không lấy phần tử đầu, tránh chấm lại thành đúng).
UPDATE student_answers a
SET answer = jsonb_build_object('choiceId', CASE WHEN jsonb_array_length(a.answer->'choiceIds') > 1 THEN NULL ELSE a.answer->'choiceIds'->0 END)
FROM single_video_questions q
WHERE a.question_id = q.id AND jsonb_typeof(a.answer->'choiceIds') = 'array';

UPDATE attempt_question_checks a
SET answer = jsonb_build_object('choiceId', CASE WHEN jsonb_array_length(a.answer->'choiceIds') > 1 THEN NULL ELSE a.answer->'choiceIds'->0 END)
FROM single_video_questions q
WHERE a.question_id = q.id AND jsonb_typeof(a.answer->'choiceIds') = 'array';

-- Các lượt lưu cả mảng đáp án; giữ nguyên thứ tự và thông tin ngoài answer.
CREATE FUNCTION pg_temp.migrate_single_video_answers(saved jsonb) RETURNS jsonb
LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN jsonb_typeof(saved) = 'array' THEN COALESCE((
        SELECT jsonb_agg(
            CASE WHEN q.id IS NOT NULL AND jsonb_typeof(entry.item#>'{answer,choiceIds}') = 'array'
                 THEN jsonb_set(entry.item, '{answer}', jsonb_build_object('choiceId', CASE WHEN jsonb_array_length(entry.item#>'{answer,choiceIds}') > 1 THEN NULL ELSE entry.item#>'{answer,choiceIds,0}' END))
                 ELSE entry.item END
            ORDER BY entry.position)
        FROM jsonb_array_elements(saved) WITH ORDINALITY AS entry(item, position)
        LEFT JOIN single_video_questions q ON q.json_id = entry.item->'questionId'
    ), '[]'::jsonb) ELSE saved END;
$$;

UPDATE attempt_video_groups
SET answers = pg_temp.migrate_single_video_answers(answers)
WHERE answers IS DISTINCT FROM pg_temp.migrate_single_video_answers(answers);

UPDATE student_exercise_attempts
SET draft_answers = pg_temp.migrate_single_video_answers(draft_answers)
WHERE draft_answers IS DISTINCT FROM pg_temp.migrate_single_video_answers(draft_answers);

UPDATE placement_attempts
SET draft_answers = pg_temp.migrate_single_video_answers(draft_answers)
WHERE draft_answers IS DISTINCT FROM pg_temp.migrate_single_video_answers(draft_answers);

UPDATE placement_attempts
SET answers = pg_temp.migrate_single_video_answers(answers)
WHERE answers IS DISTINCT FROM pg_temp.migrate_single_video_answers(answers);

DROP FUNCTION pg_temp.migrate_single_video_answers(jsonb);

UPDATE questions SET type = 'CHOICE_ONE' WHERE type = 'MCQ';
UPDATE questions SET type = 'CHOICE_ONE', topic_tags = ARRAY['CONNECTIVE'] WHERE type = 'CONNECTIVE_MCQ';
UPDATE questions SET type = 'CHOICE_MANY' WHERE type = 'CHOICE_MULTI';

UPDATE questions
SET type = 'CHOICE_ONE', payload = NULL, topic_tags = ARRAY['CONNECTIVE']
WHERE id IN (SELECT id FROM single_video_questions);

UPDATE questions
SET type = 'CHOICE_MANY', payload = '{"scoring":"ALL"}', topic_tags = ARRAY['CONNECTIVE']
WHERE type = 'VIDEO_CONNECTIVE';

UPDATE questions
SET variant = CASE payload->'options'
        WHEN '["TRUE","FALSE"]'::jsonb THEN 'TF'
        WHEN '["TRUE","FALSE","NOT_GIVEN"]'::jsonb THEN 'TFNG'
        WHEN '["YES","NO","NOT_GIVEN"]'::jsonb THEN 'YNNG'
    END,
    payload = NULLIF(payload - 'options', '{}'::jsonb),
    answer_key = CASE WHEN answer_key ? 'answer'
        THEN jsonb_build_object('value', answer_key->'answer') ELSE answer_key END
WHERE type = 'TRUE_FALSE' AND jsonb_typeof(payload) = 'object';

DO $$
DECLARE
    invalid_id bigint;
BEGIN
    SELECT id INTO invalid_id FROM questions WHERE type = 'TRUE_FALSE' AND variant IS NULL LIMIT 1;
    IF invalid_id IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate TRUE_FALSE question %: unsupported payload.options', invalid_id;
    END IF;
END $$;

UPDATE questions SET type = 'TRUE_FALSE', variant = 'TFNG' WHERE type = 'IELTS_TFNG';
UPDATE questions SET type = 'TRUE_FALSE', variant = 'YNNG' WHERE type = 'IELTS_YNNG';

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_variant CHECK (variant IS NULL OR variant IN ('TF', 'TFNG', 'YNNG')),
    ADD CONSTRAINT ck_questions_topic_tags CHECK (topic_tags <@ ARRAY['CONNECTIVE', 'GRAMMAR']::varchar[]),
    ADD CONSTRAINT ck_questions_type_v8 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'CONNECTIVE_MATCH', 'CONNECTIVE_CLOZE', 'CONNECTIVE_REWRITE',
        'GRAMMAR_IDENTIFY', 'GRAMMAR_SPOT_FIX', 'GRAMMAR_BUILD', 'GRAMMAR_REWRITE', 'WRITING', 'SPEAKING',
        'FILL_TEXT', 'WORD_BANK', 'MATCH_OPTIONS', 'LETTER_ORDER', 'DICTATION', 'LISTEN_FORM', 'LISTEN_RECORD',
        'IELTS_MATCH_INFO', 'IELTS_MATCH_HEADINGS', 'IELTS_MATCH_FEATURES',
        'IELTS_MATCH_ENDINGS', 'IELTS_MATCHING', 'IELTS_SENTENCE', 'IELTS_SUMMARY', 'IELTS_SUMMARY_BANK',
        'IELTS_NOTE', 'IELTS_TABLE', 'IELTS_FLOWCHART', 'IELTS_FORM', 'IELTS_DIAGRAM', 'IELTS_MAP',
        'IELTS_SHORT', 'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE', 'SPEAKING_REFLEX'));
