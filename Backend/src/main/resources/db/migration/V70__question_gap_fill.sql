-- D-202: gộp 14 kiểu điền chỗ trống thành GAP_FILL, giữ nguyên điểm và phiên bản đáp án.
ALTER TABLE questions
    DROP CONSTRAINT ck_questions_type_v8,
    DROP CONSTRAINT ck_questions_variant;

CREATE FUNCTION pg_temp.norm(v text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
    SELECT lower(regexp_replace(v, '^\s+|\s+$', '', 'g'))
$$;

-- Hộp từ của WORD_BANK: id w1..wN theo thứ tự cũ; norm là dạng so của grader cũ (trim + chữ thường).
CREATE TEMP TABLE wb_words ON COMMIT DROP AS
SELECT q.id AS question_id, 'w' || w.ord AS word_id, w.text, pg_temp.norm(w.text) AS norm, w.ord
FROM questions q, jsonb_array_elements_text(q.payload->'words') WITH ORDINALITY AS w(text, ord)
WHERE q.type = 'WORD_BANK';

DO $$
DECLARE
    bad bigint;
BEGIN
    SELECT id INTO bad FROM questions
    WHERE type IN ('CONNECTIVE_CLOZE', 'WORD_BANK')
      AND EXISTS (SELECT 1 FROM jsonb_array_elements_text(payload->'blanks') b WHERE b !~ '^[A-Za-z0-9_-]{1,40}$')
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate question %: blank id does not match [A-Za-z0-9_-]{1,40}', bad;
    END IF;

    SELECT id INTO bad FROM questions
    WHERE type IN ('LISTEN_FORM', 'IELTS_FORM', 'IELTS_SUMMARY', 'IELTS_SUMMARY_BANK', 'IELTS_NOTE', 'IELTS_TABLE', 'IELTS_FLOWCHART', 'IELTS_DIAGRAM')
      AND coalesce(payload->>'slot', '') !~ '^[A-Za-z0-9_-]{1,40}$'
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate question %: slot does not match [A-Za-z0-9_-]{1,40}', bad;
    END IF;

    SELECT q.id INTO bad FROM (SELECT id, answer_key FROM questions WHERE type = 'WORD_BANK') q, jsonb_each_text(q.answer_key->'blanks') e
    WHERE NOT EXISTS (SELECT 1 FROM wb_words w WHERE w.question_id = q.id AND w.norm = pg_temp.norm(e.value))
    LIMIT 1;
    IF bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot migrate WORD_BANK question %: answer is not a word in the bank', bad;
    END IF;
END $$;

-- kind: cách đổi câu trả lời đã lưu. A1 {text} -> {gaps:{"1":text}}; B {text} -> {value}; CLOZE {blanks} -> {gaps};
-- BANK {blanks:{id:chữ}} -> {gaps:{id:id từ}}; PICK {word} -> {value}.
CREATE TEMP TABLE gap_map ON COMMIT DROP AS
SELECT q.id AS question_id, to_jsonb(q.id) AS json_id,
       CASE
           WHEN q.type IN ('FILL_TEXT', 'DICTATION', 'IELTS_SENTENCE', 'IELTS_SHORT') THEN 'A1'
           WHEN q.type = 'CONNECTIVE_CLOZE' THEN 'CLOZE'
           WHEN q.type = 'WORD_BANK' THEN 'BANK'
           WHEN q.type = 'IELTS_SUMMARY_BANK' THEN 'PICK'
           ELSE 'B'
       END AS kind,
       (SELECT jsonb_object_agg(w.norm, w.word_id) FROM wb_words w WHERE w.question_id = q.id) AS word_ids
FROM questions q
WHERE q.type IN ('FILL_TEXT', 'WORD_BANK', 'CONNECTIVE_CLOZE', 'DICTATION', 'LISTEN_FORM', 'IELTS_SENTENCE', 'IELTS_SUMMARY',
                 'IELTS_SUMMARY_BANK', 'IELTS_NOTE', 'IELTS_TABLE', 'IELTS_FLOWCHART', 'IELTS_FORM', 'IELTS_DIAGRAM', 'IELTS_SHORT');

CREATE INDEX ON gap_map (question_id);
CREATE INDEX ON gap_map (json_id);
ANALYZE gap_map;

CREATE FUNCTION pg_temp.convert_answer(kind text, word_ids jsonb, a jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN jsonb_typeof(a) IS DISTINCT FROM 'object' THEN a
        WHEN kind = 'A1' AND a ? 'text' THEN jsonb_build_object('gaps', jsonb_build_object('1', a->'text'))
        WHEN kind = 'B' AND a ? 'text' THEN jsonb_build_object('value', a->'text')
        WHEN kind = 'CLOZE' AND a ? 'blanks' THEN jsonb_build_object('gaps', a->'blanks')
        WHEN kind = 'PICK' AND a ? 'word' THEN jsonb_build_object('value', a->'word')
        WHEN kind = 'BANK' AND jsonb_typeof(a->'blanks') = 'object' THEN jsonb_build_object('gaps', (
            SELECT coalesce(jsonb_object_agg(e.key, CASE WHEN jsonb_typeof(e.value) = 'string' THEN word_ids->pg_temp.norm(e.value #>> '{}') END), '{}'::jsonb)
            FROM jsonb_each(a->'blanks') e))
        ELSE a
    END
$$;

-- Các lượt lưu cả mảng [{questionId, answer, ...}]: giữ thứ tự và thông tin ngoài answer.
CREATE FUNCTION pg_temp.convert_saved(saved jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
    SELECT CASE WHEN jsonb_typeof(saved) = 'array' THEN COALESCE((
        SELECT jsonb_agg(
            CASE WHEN m.question_id IS NOT NULL AND entry.item ? 'answer'
                 THEN jsonb_set(entry.item, '{answer}', pg_temp.convert_answer(m.kind, m.word_ids, entry.item->'answer'))
                 ELSE entry.item END
            ORDER BY entry.position)
        FROM jsonb_array_elements(saved) WITH ORDINALITY AS entry(item, position)
        LEFT JOIN gap_map m ON m.json_id = entry.item->'questionId'
    ), '[]'::jsonb) ELSE saved END
$$;

-- Chỉ động đến lượt có nhắc một câu cần đổi; convert_saved chỉ chạy một lần mỗi dòng (ở SET).
CREATE FUNCTION pg_temp.refs_gap(saved jsonb) RETURNS boolean LANGUAGE sql STABLE AS $$
    SELECT jsonb_typeof(saved) = 'array'
       AND EXISTS (SELECT 1 FROM jsonb_array_elements(saved) e JOIN gap_map m ON m.json_id = e->'questionId')
$$;

UPDATE student_answers a
SET answer = pg_temp.convert_answer(m.kind, m.word_ids, a.answer)
FROM gap_map m
WHERE a.question_id = m.question_id AND a.answer IS DISTINCT FROM pg_temp.convert_answer(m.kind, m.word_ids, a.answer);

UPDATE attempt_question_checks a
SET answer = pg_temp.convert_answer(m.kind, m.word_ids, a.answer)
FROM gap_map m
WHERE a.question_id = m.question_id AND a.answer IS DISTINCT FROM pg_temp.convert_answer(m.kind, m.word_ids, a.answer);

UPDATE attempt_video_groups SET answers = pg_temp.convert_saved(answers) WHERE pg_temp.refs_gap(answers);
UPDATE student_exercise_attempts SET draft_answers = pg_temp.convert_saved(draft_answers) WHERE pg_temp.refs_gap(draft_answers);
UPDATE placement_attempts SET draft_answers = pg_temp.convert_saved(draft_answers) WHERE pg_temp.refs_gap(draft_answers);
UPDATE placement_attempts SET answers = pg_temp.convert_saved(answers) WHERE pg_temp.refs_gap(answers);

-- Cách A, một chỗ trống "1", không có text: FILL_TEXT, DICTATION.
UPDATE questions
SET payload = jsonb_build_object('gaps', jsonb_build_array(jsonb_strip_nulls(
        jsonb_build_object('id', '1', 'mode', 'TYPE', 'maxWords', payload->'maxWords')))),
    answer_key = jsonb_build_object('gaps', jsonb_build_object('1', jsonb_build_object('accepted', coalesce(answer_key->'accepted', '[]'::jsonb)))),
    variant = CASE WHEN type = 'DICTATION' THEN 'DICTATION' END,
    type = 'GAP_FILL'
WHERE type IN ('FILL_TEXT', 'DICTATION');

-- before/after là chữ tự do: {x} trong đó đổi thành [x] để không thành chỗ trống phụ.
CREATE FUNCTION pg_temp.unbrace(v text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
    SELECT regexp_replace(v, '\{([A-Za-z0-9_-]{1,40})\}', '[\1]', 'g')
$$;

-- IELTS_SENTENCE: text = before {1} after (dấu câu đầu after dính liền chỗ trống).
UPDATE questions
SET payload = jsonb_strip_nulls(jsonb_build_object(
        'text', nullif(btrim(coalesce(btrim(pg_temp.unbrace(payload->>'before')), '') || ' {1}'
            || CASE WHEN btrim(pg_temp.unbrace(payload->>'after')) ~ '^[.,;:!?]' THEN '' ELSE ' ' END || coalesce(btrim(pg_temp.unbrace(payload->>'after')), '')), ''),
        'gaps', jsonb_build_array(jsonb_build_object('id', '1', 'mode', 'TYPE', 'maxWords', payload->'maxWords')))),
    answer_key = jsonb_build_object('gaps', jsonb_build_object('1', jsonb_build_object('accepted', coalesce(answer_key->'accepted', '[]'::jsonb)))),
    variant = 'SENTENCE',
    type = 'GAP_FILL'
WHERE type = 'IELTS_SENTENCE';

-- IELTS_SHORT: câu hỏi chuyển xuống đề câu (prompt, prompt_html nếu có).
UPDATE questions
SET prompt = CASE WHEN btrim(prompt) = '' THEN payload->>'question' ELSE prompt || E'\n' || (payload->>'question') END,
    prompt_html = CASE WHEN prompt_html IS NULL THEN NULL
        ELSE prompt_html || '<p>' || replace(replace(replace(payload->>'question', '&', '&amp;'), '<', '&lt;'), '>', '&gt;') || '</p>' END,
    payload = jsonb_build_object('gaps', jsonb_build_array(jsonb_strip_nulls(
        jsonb_build_object('id', '1', 'mode', 'TYPE', 'maxWords', payload->'maxWords')))),
    answer_key = jsonb_build_object('gaps', jsonb_build_object('1', jsonb_build_object('accepted', coalesce(answer_key->'accepted', '[]'::jsonb)))),
    variant = 'SHORT',
    type = 'GAP_FILL'
WHERE type = 'IELTS_SHORT';

-- CONNECTIVE_CLOZE: blanks -> gaps, labels -> label từng chỗ; scoring ALL giữ cách chấm cũ (đúng hết mới có điểm).
UPDATE questions
SET payload = jsonb_strip_nulls(jsonb_build_object(
        'text', payload->'text', 'scoring', 'ALL',
        'gaps', (SELECT jsonb_agg(jsonb_build_object('id', b.id, 'mode', 'TYPE', 'label', payload->'labels'->b.id) ORDER BY b.ord)
                 FROM jsonb_array_elements_text(payload->'blanks') WITH ORDINALITY AS b(id, ord)))),
    answer_key = jsonb_build_object('gaps', (SELECT jsonb_object_agg(e.key, jsonb_build_object('accepted', e.value))
                                             FROM jsonb_each(answer_key->'blanks') e)),
    topic_tags = CASE WHEN 'CONNECTIVE' = ANY(topic_tags) THEN topic_tags ELSE topic_tags || ARRAY['CONNECTIVE']::varchar[] END,
    type = 'GAP_FILL'
WHERE type = 'CONNECTIVE_CLOZE';

-- WORD_BANK: words -> bank.words (id w1..wN), đáp án chữ -> id từ; scoring giữ nguyên (vắng = PARTIAL).
UPDATE questions q
SET payload = jsonb_strip_nulls(jsonb_build_object(
        'text', q.payload->'text', 'scoring', q.payload->'scoring',
        'gaps', (SELECT jsonb_agg(jsonb_build_object('id', b.id, 'mode', 'BANK') ORDER BY b.ord)
                 FROM jsonb_array_elements_text(q.payload->'blanks') WITH ORDINALITY AS b(id, ord)),
        'bank', jsonb_build_object(
            'words', (SELECT jsonb_agg(jsonb_build_object('id', w.word_id, 'text', w.text) ORDER BY w.ord) FROM wb_words w WHERE w.question_id = q.id),
            'reuse', coalesce(q.payload->'allowReuse', 'false'::jsonb)))),
    answer_key = jsonb_build_object('gaps', (SELECT jsonb_object_agg(e.key, jsonb_build_object('option', w.word_id))
                                             FROM jsonb_each_text(q.answer_key->'blanks') e
                                             JOIN wb_words w ON w.question_id = q.id AND w.norm = pg_temp.norm(e.value))),
    type = 'GAP_FILL'
WHERE q.type = 'WORD_BANK';

-- Cách B: chỗ trống nằm trong bố cục của nhóm.
UPDATE questions
SET payload = jsonb_strip_nulls(jsonb_build_object('slot', payload->'slot', 'mode', 'TYPE',
        'maxWords', payload->'maxWords', 'description', payload->'description')),
    variant = CASE type
        WHEN 'LISTEN_FORM' THEN 'FORM' WHEN 'IELTS_FORM' THEN 'FORM' WHEN 'IELTS_SUMMARY' THEN 'SUMMARY'
        WHEN 'IELTS_NOTE' THEN 'NOTE' WHEN 'IELTS_TABLE' THEN 'TABLE' WHEN 'IELTS_FLOWCHART' THEN 'FLOWCHART'
        WHEN 'IELTS_DIAGRAM' THEN 'DIAGRAM' END,
    type = 'GAP_FILL'
WHERE type IN ('LISTEN_FORM', 'IELTS_FORM', 'IELTS_SUMMARY', 'IELTS_NOTE', 'IELTS_TABLE', 'IELTS_FLOWCHART', 'IELTS_DIAGRAM');

UPDATE questions
SET payload = jsonb_build_object('slot', payload->'slot', 'mode', 'BANK'),
    answer_key = jsonb_build_object('option', answer_key->'word'),
    variant = 'SUMMARY',
    type = 'GAP_FILL'
WHERE type = 'IELTS_SUMMARY_BANK';

-- Bố cục TEXT_BANK gộp vào TEXT: words, reuse -> bank.
UPDATE question_groups
SET layout = (layout - 'words' - 'reuse') || jsonb_build_object('kind', 'TEXT',
        'bank', jsonb_build_object('words', layout->'words', 'reuse', coalesce(layout->'reuse', 'false'::jsonb)))
WHERE layout->>'kind' = 'TEXT_BANK';

DROP FUNCTION pg_temp.convert_saved(jsonb);
DROP FUNCTION pg_temp.refs_gap(jsonb);
DROP FUNCTION pg_temp.unbrace(text);
DROP FUNCTION pg_temp.convert_answer(text, jsonb, jsonb);
DROP FUNCTION pg_temp.norm(text);

ALTER TABLE questions
    ADD CONSTRAINT ck_questions_variant CHECK (variant IS NULL OR variant IN (
        'TF', 'TFNG', 'YNNG', 'DICTATION', 'SENTENCE', 'SUMMARY', 'NOTE', 'TABLE', 'FLOWCHART', 'FORM', 'DIAGRAM', 'SHORT')),
    ADD CONSTRAINT ck_questions_type_v9 CHECK (type IN (
        'CHOICE_ONE', 'CHOICE_MANY', 'TRUE_FALSE', 'GAP_FILL', 'CONNECTIVE_MATCH', 'CONNECTIVE_REWRITE',
        'GRAMMAR_IDENTIFY', 'GRAMMAR_SPOT_FIX', 'GRAMMAR_BUILD', 'GRAMMAR_REWRITE', 'WRITING', 'SPEAKING',
        'MATCH_OPTIONS', 'LETTER_ORDER', 'LISTEN_RECORD',
        'IELTS_MATCH_INFO', 'IELTS_MATCH_HEADINGS', 'IELTS_MATCH_FEATURES',
        'IELTS_MATCH_ENDINGS', 'IELTS_MATCHING', 'IELTS_MAP',
        'VIDEO_SHORT', 'VIDEO_CUE', 'VIDEO_DISCUSS', 'VIDEO_PICTURE', 'SPEAKING_REFLEX'));
