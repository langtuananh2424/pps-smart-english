-- D-202: gộp 6 kiểu ngữ pháp thành ORDER, PICK_IN_TEXT, FIX_ERROR, REWRITE. Đổi bảng questions; câu trả lời đã lưu
-- ({order}, {spans}, {position, correction}, {text}) đã đúng hình dạng đích nên giữ nguyên, trừ {order} của GRAMMAR_BUILD đổi theo id khối mới;
-- điểm và phiên bản đáp án giữ nguyên.
ALTER TABLE questions DROP CONSTRAINT ck_questions_type_v10;

-- Dừng toàn bộ nếu dữ liệu không đổi được mà giữ nghĩa:
--  * GRAMMAR_BUILD: quá 30 khối (ORDER chỉ chấm tới 30); order không phải mảng id khớp đúng một lần với khối (lặp, thiếu, thừa hoặc id lạ).
--  * LETTER_ORDER: word không phải chuỗi.
DO $$
DECLARE
    bad bigint;
BEGIN
    SELECT q.id INTO bad FROM questions q
    WHERE q.type = 'GRAMMAR_BUILD'
      AND (jsonb_typeof(q.answer_key->'order') IS DISTINCT FROM 'array'
           OR jsonb_typeof(q.payload->'blocks') IS DISTINCT FROM 'array'
           OR CASE WHEN jsonb_typeof(q.answer_key->'order') = 'array' AND jsonb_typeof(q.payload->'blocks') = 'array'
                   THEN jsonb_array_length(q.payload->'blocks') > 30
                     OR jsonb_array_length(q.answer_key->'order') <> jsonb_array_length(q.payload->'blocks')
                     OR jsonb_array_length(q.answer_key->'order') <> (
                         SELECT count(DISTINCT o) FROM jsonb_array_elements_text(q.answer_key->'order') o
                         JOIN jsonb_array_elements(q.payload->'blocks') b ON b->>'id' = o)
                   ELSE true END)
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate GRAMMAR_BUILD question %: more than 30 blocks, or answer order is not each block id exactly once', bad;
    END IF;

    SELECT q.id INTO bad FROM questions q
    WHERE q.type = 'LETTER_ORDER' AND jsonb_typeof(q.answer_key->'word') IS DISTINCT FROM 'string'
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate LETTER_ORDER question %: answer word is not a string', bad;
    END IF;
END $$;

-- Id khối của GRAMMAR_BUILD cũ (b1..bN) theo thứ tự đúng: đổi sang id ngẫu nhiên để id không lộ đáp án (mọi ORDER đều vậy).
-- ids: {idCũ: idMới}; câu trả lời đã lưu {order:[id]} đổi theo cùng bảng này.
CREATE TEMP TABLE order_map ON COMMIT DROP AS
SELECT q.id AS question_id, to_jsonb(q.id) AS json_id,
       (SELECT jsonb_object_agg(b->>'id', substr(md5(random()::text || (b->>'id')), 1, 6))
        FROM jsonb_array_elements(q.payload->'blocks') b) AS ids
FROM questions q
WHERE q.type = 'GRAMMAR_BUILD';

CREATE INDEX ON order_map (question_id);
CREATE INDEX ON order_map (json_id);
ANALYZE order_map;

-- 6 ký tự hex ngẫu nhiên có thể trùng nhau trong một câu (xác suất rất nhỏ): dừng thay vì ghi câu hỏng.
DO $$
DECLARE
    bad bigint;
BEGIN
    SELECT m.question_id INTO bad FROM order_map m
    WHERE (SELECT count(DISTINCT v) FROM jsonb_each_text(m.ids) e(k, v)) <> (SELECT count(*) FROM jsonb_object_keys(m.ids))
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Random block ids collided for question %, rerun the migration', bad;
    END IF;
END $$;

CREATE FUNCTION pg_temp.remap_answer(ids jsonb, a jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN jsonb_typeof(a) IS DISTINCT FROM 'object' OR jsonb_typeof(a->'order') IS DISTINCT FROM 'array' THEN a
        ELSE jsonb_set(a, '{order}', COALESCE((
            SELECT jsonb_agg(CASE WHEN jsonb_typeof(e) IN ('string', 'number') AND ids ? (e #>> '{}')
                                  THEN to_jsonb(ids->>(e #>> '{}')) ELSE e END ORDER BY t.ord)
            FROM jsonb_array_elements(a->'order') WITH ORDINALITY t(e, ord)), '[]'::jsonb))
    END
$$;

-- Các lượt lưu cả mảng [{questionId, answer, ...}]: giữ thứ tự và thông tin ngoài answer.
CREATE FUNCTION pg_temp.remap_saved(saved jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN jsonb_typeof(saved) = 'array' THEN COALESCE((
        SELECT jsonb_agg(
            CASE WHEN m.question_id IS NOT NULL AND entry.item ? 'answer'
                 THEN jsonb_set(entry.item, '{answer}', pg_temp.remap_answer(m.ids, entry.item->'answer'))
                 ELSE entry.item END
            ORDER BY entry.position)
        FROM jsonb_array_elements(saved) WITH ORDINALITY AS entry(item, position)
        LEFT JOIN order_map m ON m.json_id = entry.item->'questionId'
    ), '[]'::jsonb) ELSE saved END
$$;

CREATE FUNCTION pg_temp.refs_order(saved jsonb) RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT jsonb_typeof(saved) = 'array'
       AND EXISTS (SELECT 1 FROM jsonb_array_elements(saved) e JOIN order_map m ON m.json_id = e->'questionId')
$$;

-- Mỗi dòng gọi remap_answer đúng một lần (ở subquery), chỉ ghi khi giá trị đổi.
UPDATE student_answers a
SET answer = c.converted
FROM (SELECT s.id, pg_temp.remap_answer(m.ids, s.answer) AS converted
      FROM student_answers s JOIN order_map m ON m.question_id = s.question_id) c
WHERE a.id = c.id AND a.answer IS DISTINCT FROM c.converted;

UPDATE attempt_question_checks a
SET answer = c.converted
FROM (SELECT s.id, pg_temp.remap_answer(m.ids, s.answer::jsonb) AS converted
      FROM attempt_question_checks s JOIN order_map m ON m.question_id = s.question_id) c
WHERE a.id = c.id AND a.answer::jsonb IS DISTINCT FROM c.converted;

UPDATE attempt_video_groups SET answers = pg_temp.remap_saved(answers) WHERE pg_temp.refs_order(answers);
UPDATE student_exercise_attempts SET draft_answers = pg_temp.remap_saved(draft_answers) WHERE pg_temp.refs_order(draft_answers);
UPDATE placement_attempts SET draft_answers = pg_temp.remap_saved(draft_answers) WHERE pg_temp.refs_order(draft_answers);
UPDATE placement_attempts SET answers = pg_temp.remap_saved(answers) WHERE pg_temp.refs_order(answers);

-- GRAMMAR_BUILD: blocks -> units (join SPACE, id mới), order -> accepted = chữ các khối theo thứ tự đúng, cách nhau dấu cách.
UPDATE questions q
SET payload = jsonb_build_object('units', (
            SELECT jsonb_agg(jsonb_set(b, '{id}', to_jsonb(m.ids->>(b->>'id'))) ORDER BY t.ord)
            FROM jsonb_array_elements(q.payload->'blocks') WITH ORDINALITY t(b, ord)), 'join', 'SPACE'),
    answer_key = jsonb_build_object('accepted', jsonb_build_array((
        SELECT string_agg(b->>'text', ' ' ORDER BY o.ord)
        FROM jsonb_array_elements_text(q.answer_key->'order') WITH ORDINALITY o(id, ord)
        JOIN jsonb_array_elements(q.payload->'blocks') b ON b->>'id' = o.id))),
    topic_tags = CASE WHEN 'GRAMMAR' = ANY(topic_tags) THEN topic_tags ELSE topic_tags || ARRAY['GRAMMAR']::varchar[] END,
    type = 'ORDER'
FROM order_map m
WHERE q.id = m.question_id;

DROP FUNCTION pg_temp.refs_order(jsonb);
DROP FUNCTION pg_temp.remap_saved(jsonb);
DROP FUNCTION pg_temp.remap_answer(jsonb, jsonb);

-- LETTER_ORDER: letters[{id,ch}] -> units[{id,text}] (join NONE), word -> accepted. Không thêm thẻ chủ đề.
UPDATE questions q
SET payload = jsonb_build_object('units', coalesce((
            SELECT jsonb_agg(jsonb_build_object('id', l->'id', 'text', l->'ch') ORDER BY t.ord)
            FROM jsonb_array_elements(CASE WHEN jsonb_typeof(q.payload->'letters') = 'array' THEN q.payload->'letters' ELSE '[]'::jsonb END)
                 WITH ORDINALITY t(l, ord)), '[]'::jsonb), 'join', 'NONE'),
    answer_key = jsonb_build_object('accepted', CASE WHEN jsonb_typeof(q.answer_key->'word') = 'string' THEN jsonb_build_array(q.answer_key->'word') ELSE '[]'::jsonb END),
    type = 'ORDER'
WHERE q.type = 'LETTER_ORDER';

-- GRAMMAR_IDENTIFY: mặc định cũ thành tường minh (chọn cụm, điểm lẻ).
UPDATE questions
SET payload = payload || '{"select":"PHRASE","scoring":"PARTIAL"}'::jsonb,
    topic_tags = CASE WHEN 'GRAMMAR' = ANY(topic_tags) THEN topic_tags ELSE topic_tags || ARRAY['GRAMMAR']::varchar[] END,
    type = 'PICK_IN_TEXT'
WHERE type = 'GRAMMAR_IDENTIFY';

UPDATE questions
SET topic_tags = CASE WHEN 'GRAMMAR' = ANY(topic_tags) THEN topic_tags ELSE topic_tags || ARRAY['GRAMMAR']::varchar[] END,
    type = 'FIX_ERROR'
WHERE type = 'GRAMMAR_SPOT_FIX';

-- Hai kiểu viết lại: acceptedAnswers -> accepted; thẻ chủ đề theo kiểu cũ.
UPDATE questions
SET answer_key = CASE WHEN answer_key ? 'acceptedAnswers'
                      THEN (answer_key - 'acceptedAnswers') || jsonb_build_object('accepted', answer_key->'acceptedAnswers')
                      ELSE answer_key END,
    topic_tags = CASE
        WHEN type = 'CONNECTIVE_REWRITE' AND NOT 'CONNECTIVE' = ANY(topic_tags) THEN topic_tags || ARRAY['CONNECTIVE']::varchar[]
        WHEN type = 'GRAMMAR_REWRITE' AND NOT 'GRAMMAR' = ANY(topic_tags) THEN topic_tags || ARRAY['GRAMMAR']::varchar[]
        ELSE topic_tags END,
    type = 'REWRITE'
WHERE type IN ('CONNECTIVE_REWRITE', 'GRAMMAR_REWRITE');

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_type_v11 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'MATCH', 'ORDER', 'PICK_IN_TEXT', 'FIX_ERROR', 'REWRITE',
        'WRITING', 'SPEAKING', 'LISTEN_RECORD',
        'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE', 'SPEAKING_REFLEX'));
