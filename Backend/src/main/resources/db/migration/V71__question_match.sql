-- D-202: gộp 8 kiểu ghép thành MATCH; mã lựa chọn của MATCH Cách B và GAP_FILL chọn từ danh sách/hộp so nguyên văn,
-- nên key và câu trả lời đã lưu đổi về đúng id. Giữ nguyên điểm và phiên bản đáp án.
ALTER TABLE questions
    DROP CONSTRAINT ck_questions_type_v9,
    DROP CONSTRAINT ck_questions_variant;

-- Dạng so của grader cũ (bỏ khoảng trắng đầu cuối, chữ thường).
CREATE FUNCTION pg_temp.norm(v text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
    SELECT lower(regexp_replace(v, '^\s+|\s+$', '', 'g'))
$$;

-- Id thật ứng với v: đúng nguyên văn thì giữ, khớp sau chuẩn hóa đúng một id thì lấy id đó, còn lại null (không khớp hoặc mơ hồ).
CREATE FUNCTION pg_temp.resolve_id(ids jsonb, v text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
    SELECT CASE
        WHEN v IS NULL THEN NULL
        WHEN ids ? v THEN v
        ELSE (SELECT CASE WHEN count(*) = 1 THEN min(e) END FROM jsonb_array_elements_text(ids) e WHERE pg_temp.norm(e) = pg_temp.norm(v))
    END
$$;

-- Giá trị JSON đã đưa về id thật; không phải chuỗi hoặc không khớp thì giữ nguyên (vốn đã sai).
CREATE FUNCTION pg_temp.pick(ids jsonb, v jsonb) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $$
    SELECT CASE WHEN jsonb_typeof(v) = 'string' THEN coalesce(to_jsonb(pg_temp.resolve_id(ids, v #>> '{}')), v) ELSE v END
$$;

CREATE FUNCTION pg_temp.id_list(arr jsonb) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $$
    SELECT coalesce(jsonb_agg(e->>'id'), '[]'::jsonb)
    FROM jsonb_array_elements(CASE WHEN jsonb_typeof(arr) = 'array' THEN arr ELSE '[]'::jsonb END) e
$$;

-- kind: cách đổi câu trả lời đã lưu.
--   PAIRS: CONNECTIVE_MATCH {pairs} -> {matches}.
--   OPT:   IELTS_* {option} -> {value}, đưa về id của bố cục nhóm.
--   VAL:   GAP_FILL Cách B chọn từ danh sách/hộp {value}, đưa về id.
--   GAPS:  GAP_FILL Cách A {gaps:{id:lựa chọn}}, đưa về id của từng chỗ trống chọn.
-- ids: mảng id (OPT, VAL) hoặc object {gapId: mảng id} (GAPS).
CREATE TEMP TABLE match_map ON COMMIT DROP AS
SELECT q.id AS question_id, to_jsonb(q.id) AS json_id,
       CASE
           WHEN q.type = 'CONNECTIVE_MATCH' THEN 'PAIRS'
           WHEN q.type <> 'GAP_FILL' THEN 'OPT'
           WHEN q.payload ? 'slot' THEN 'VAL'
           ELSE 'GAPS'
       END AS kind,
       CASE
           WHEN q.type = 'CONNECTIVE_MATCH' THEN NULL
           WHEN q.type <> 'GAP_FILL' THEN pg_temp.id_list(g.layout->'options')
           WHEN q.payload ? 'slot' THEN CASE q.payload->>'mode' WHEN 'SELECT' THEN pg_temp.id_list(q.payload->'options')
                                                               ELSE pg_temp.id_list(g.layout->'bank'->'words') END
           ELSE (SELECT jsonb_object_agg(x->>'id', CASE x->>'mode' WHEN 'SELECT' THEN pg_temp.id_list(x->'options')
                                                                   ELSE pg_temp.id_list(q.payload->'bank'->'words') END)
                 FROM jsonb_array_elements(q.payload->'gaps') x WHERE x->>'mode' IN ('SELECT', 'BANK'))
       END AS ids
FROM questions q
LEFT JOIN question_groups g ON g.id = q.group_id
WHERE CASE
    WHEN q.type = 'GAP_FILL' THEN
        CASE WHEN q.payload ? 'slot' THEN q.payload->>'mode' IN ('SELECT', 'BANK')
             ELSE EXISTS (SELECT 1 FROM jsonb_array_elements(q.payload->'gaps') x WHERE x->>'mode' IN ('SELECT', 'BANK')) END
    ELSE q.type IN ('CONNECTIVE_MATCH', 'IELTS_MATCH_INFO', 'IELTS_MATCH_HEADINGS', 'IELTS_MATCH_FEATURES', 'IELTS_MATCH_ENDINGS',
                    'IELTS_MATCHING', 'IELTS_MAP')
END;

CREATE INDEX ON match_map (question_id);
CREATE INDEX ON match_map (json_id);
ANALYZE match_map;

-- Khóa không khớp id nào (kể cả khi bỏ khoảng trắng và hoa thường) thì không đổi được mà không đổi nghĩa câu: dừng toàn bộ.
DO $$
DECLARE
    bad bigint;
BEGIN
    SELECT m.question_id INTO bad FROM match_map m JOIN questions q ON q.id = m.question_id
    WHERE m.kind = 'OPT' AND pg_temp.resolve_id(m.ids, q.answer_key->>'option') IS NULL
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate question %: answer option matches no (or several) ids in the group layout', bad;
    END IF;

    SELECT m.question_id INTO bad FROM match_map m JOIN questions q ON q.id = m.question_id
    WHERE m.kind = 'VAL' AND pg_temp.resolve_id(m.ids, q.answer_key->>'option') IS NULL
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate question %: answer option matches no (or several) ids in the options or word bank', bad;
    END IF;

    SELECT m.question_id INTO bad FROM match_map m JOIN questions q ON q.id = m.question_id,
         jsonb_each(q.answer_key->'gaps') e
    WHERE m.kind = 'GAPS' AND m.ids ? e.key AND pg_temp.resolve_id(m.ids->e.key, e.value->>'option') IS NULL
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate question %: gap option matches no (or several) ids in the options or word bank', bad;
    END IF;
END $$;

CREATE FUNCTION pg_temp.convert_answer(kind text, ids jsonb, a jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN jsonb_typeof(a) IS DISTINCT FROM 'object' THEN a
        WHEN kind = 'PAIRS' AND a ? 'pairs' THEN jsonb_build_object('matches', a->'pairs')
        WHEN kind = 'OPT' AND a ? 'option' THEN jsonb_build_object('value', pg_temp.pick(ids, a->'option'))
        WHEN kind = 'VAL' AND a ? 'value' THEN jsonb_set(a, '{value}', pg_temp.pick(ids, a->'value'))
        WHEN kind = 'GAPS' AND jsonb_typeof(a->'gaps') = 'object' THEN jsonb_set(a, '{gaps}', (
            SELECT coalesce(jsonb_object_agg(e.key, CASE WHEN ids ? e.key THEN pg_temp.pick(ids->e.key, e.value) ELSE e.value END), '{}'::jsonb)
            FROM jsonb_each(a->'gaps') e))
        ELSE a
    END
$$;

-- Các lượt lưu cả mảng [{questionId, answer, ...}]: giữ thứ tự và thông tin ngoài answer.
CREATE FUNCTION pg_temp.convert_saved(saved jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN jsonb_typeof(saved) = 'array' THEN COALESCE((
        SELECT jsonb_agg(
            CASE WHEN m.question_id IS NOT NULL AND entry.item ? 'answer'
                 THEN jsonb_set(entry.item, '{answer}', pg_temp.convert_answer(m.kind, m.ids, entry.item->'answer'))
                 ELSE entry.item END
            ORDER BY entry.position)
        FROM jsonb_array_elements(saved) WITH ORDINALITY AS entry(item, position)
        LEFT JOIN match_map m ON m.json_id = entry.item->'questionId'
    ), '[]'::jsonb) ELSE saved END
$$;

-- Chỉ động đến lượt có nhắc một câu cần đổi; convert_saved chỉ chạy một lần mỗi dòng (ở SET).
CREATE FUNCTION pg_temp.refs_match(saved jsonb) RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT jsonb_typeof(saved) = 'array'
       AND EXISTS (SELECT 1 FROM jsonb_array_elements(saved) e JOIN match_map m ON m.json_id = e->'questionId')
$$;

-- Mỗi dòng gọi convert_answer đúng một lần (ở subquery), chỉ ghi khi giá trị đổi.
UPDATE student_answers a
SET answer = c.converted
FROM (SELECT s.id, pg_temp.convert_answer(m.kind, m.ids, s.answer) AS converted
      FROM student_answers s JOIN match_map m ON m.question_id = s.question_id) c
WHERE a.id = c.id AND a.answer IS DISTINCT FROM c.converted;

UPDATE attempt_question_checks a
SET answer = c.converted
FROM (SELECT s.id, pg_temp.convert_answer(m.kind, m.ids, s.answer::jsonb) AS converted
      FROM attempt_question_checks s JOIN match_map m ON m.question_id = s.question_id) c
WHERE a.id = c.id AND a.answer::jsonb IS DISTINCT FROM c.converted;

UPDATE attempt_video_groups SET answers = pg_temp.convert_saved(answers) WHERE pg_temp.refs_match(answers);
UPDATE student_exercise_attempts SET draft_answers = pg_temp.convert_saved(draft_answers) WHERE pg_temp.refs_match(draft_answers);
UPDATE placement_attempts SET draft_answers = pg_temp.convert_saved(draft_answers) WHERE pg_temp.refs_match(draft_answers);
UPDATE placement_attempts SET answers = pg_temp.convert_saved(answers) WHERE pg_temp.refs_match(answers);

-- Khóa GAP_FILL chọn từ danh sách/hộp về đúng id (kiểu giữ nguyên).
UPDATE questions q
SET answer_key = CASE m.kind
        WHEN 'VAL' THEN jsonb_set(q.answer_key, '{option}', pg_temp.pick(m.ids, q.answer_key->'option'))
        ELSE jsonb_set(q.answer_key, '{gaps}', (
            SELECT jsonb_object_agg(e.key, CASE WHEN m.ids ? e.key THEN jsonb_set(e.value, '{option}', pg_temp.pick(m.ids->e.key, e.value->'option')) ELSE e.value END)
            FROM jsonb_each(q.answer_key->'gaps') e))
    END
FROM match_map m
WHERE m.question_id = q.id AND m.kind IN ('VAL', 'GAPS');

-- MATCH Cách A: MATCH_OPTIONS giữ nguyên payload và key.
UPDATE questions SET type = 'MATCH' WHERE type = 'MATCH_OPTIONS';

-- CONNECTIVE_MATCH: left/right -> items/options (giữ id), pairs -> matches, chấm cả câu như trước, thêm thẻ chủ đề CONNECTIVE.
UPDATE questions
SET payload = jsonb_build_object('items', payload->'left', 'options', payload->'right', 'scoring', 'ALL', 'display', 'LINES'),
    answer_key = jsonb_build_object('matches', answer_key->'pairs'),
    topic_tags = CASE WHEN 'CONNECTIVE' = ANY(topic_tags) THEN topic_tags ELSE topic_tags || ARRAY['CONNECTIVE']::varchar[] END,
    type = 'MATCH'
WHERE type = 'CONNECTIVE_MATCH';

-- IELTS_*: Cách B, trường mô tả mục thành item, key {option} đưa về id của bố cục nhóm.
UPDATE questions q
SET payload = jsonb_build_object('item', coalesce(q.payload->>'statement', q.payload->>'paragraph', q.payload->>'stem', q.payload->>'label')),
    answer_key = jsonb_build_object('option', pg_temp.pick(m.ids, q.answer_key->'option')),
    variant = CASE q.type
        WHEN 'IELTS_MATCH_INFO' THEN 'MATCH_INFO' WHEN 'IELTS_MATCH_HEADINGS' THEN 'MATCH_HEADINGS'
        WHEN 'IELTS_MATCH_FEATURES' THEN 'MATCH_FEATURES' WHEN 'IELTS_MATCH_ENDINGS' THEN 'MATCH_ENDINGS'
        WHEN 'IELTS_MATCHING' THEN 'MATCHING' WHEN 'IELTS_MAP' THEN 'MAP' END,
    type = 'MATCH'
FROM match_map m
WHERE m.question_id = q.id AND m.kind = 'OPT';

-- Bố cục MAP: danh sách điểm đổi tên options -> points cho khỏi trùng với OPTIONS.
UPDATE question_groups
SET layout = (layout - 'options') || jsonb_build_object('points', layout->'options')
WHERE layout->>'kind' = 'MAP' AND layout ? 'options';

DROP FUNCTION pg_temp.refs_match(jsonb);
DROP FUNCTION pg_temp.convert_saved(jsonb);
DROP FUNCTION pg_temp.convert_answer(text, jsonb, jsonb);
DROP FUNCTION pg_temp.id_list(jsonb);
DROP FUNCTION pg_temp.pick(jsonb, jsonb);
DROP FUNCTION pg_temp.resolve_id(jsonb, text);
DROP FUNCTION pg_temp.norm(text);

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_variant CHECK (variant IS NULL OR variant IN (
        'TF', 'TFNG', 'YNNG', 'DICTATION', 'SENTENCE', 'SUMMARY', 'NOTE', 'TABLE', 'FLOWCHART', 'FORM', 'DIAGRAM', 'SHORT',
        'MATCH_INFO', 'MATCH_HEADINGS', 'MATCH_FEATURES', 'MATCH_ENDINGS', 'MATCHING', 'MAP')),
    ADD CONSTRAINT ck_questions_type_v10 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH', 'CONNECTIVE_REWRITE',
        'GRAMMAR_IDENTIFY', 'GRAMMAR_SPOT_FIX', 'GRAMMAR_BUILD', 'GRAMMAR_REWRITE', 'WRITING', 'SPEAKING',
        'LETTER_ORDER', 'LISTEN_RECORD',
        'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE', 'SPEAKING_REFLEX'));
