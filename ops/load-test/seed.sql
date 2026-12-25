\set VERBOSITY terse
\getenv password LT_PASSWORD
SELECT current_database() = :'prefix' AND current_user = 'loadtest'
       AND current_database() ~ '^pps-load-[0-9a-f]{12}$' AS is_test_db \gset
\if :is_test_db
\else
  SELECT 1 / 0;
\endif

BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
SELECT crypt(:'password', gen_salt('bf', 12)) AS password_hash \gset

INSERT INTO users (username, password_hash, email_verified_at)
VALUES (:'prefix' || '-teacher', :'password_hash', now()) RETURNING id AS teacher_id \gset
INSERT INTO users (username, password_hash, email_verified_at)
SELECT :'prefix' || '-s' || n, :'password_hash', now()
FROM generate_series(1, :classes * :class_size) AS n;

INSERT INTO user_profiles (user_id, display_name)
SELECT id, username FROM users WHERE starts_with(username, :'prefix' || '-');
INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM users u
JOIN roles r ON r.code = CASE WHEN u.id = :teacher_id THEN 'TEACHER' ELSE 'STUDENT' END
WHERE starts_with(u.username, :'prefix' || '-');

INSERT INTO courses (slug, title, status, delivery_mode)
VALUES (:'prefix', :'prefix', 'PUBLISHED', 'CLASS_BASED') RETURNING id AS course_id \gset
INSERT INTO course_levels (course_id, code, title, status)
VALUES (:course_id, 'A', 'Load test', 'PUBLISHED') RETURNING id AS level_id \gset
INSERT INTO topics (level_id, title, status)
VALUES (:level_id, 'Load test', 'PUBLISHED') RETURNING id AS topic_id \gset
INSERT INTO question_banks (topic_id, title, status)
VALUES (:topic_id, 'Load test quiz', 'PUBLISHED') RETURNING id AS quiz_bank_id \gset
INSERT INTO questions (bank_id, type, prompt, payload, answer_key)
VALUES (:quiz_bank_id, 'CHOICE_ONE', 'Choose the letter A.', '{}', '{}') RETURNING id AS quiz_id \gset
INSERT INTO question_choices (question_id, label, content, is_correct)
VALUES (:quiz_id, 'B', 'B', false);
INSERT INTO question_choices (question_id, label, content, is_correct)
VALUES (:quiz_id, 'A', 'A', true) RETURNING id AS choice_id \gset

INSERT INTO question_banks (topic_id, title, status)
VALUES (:topic_id, 'Load test writing', 'PUBLISHED') RETURNING id AS writing_bank_id \gset
INSERT INTO questions (bank_id, type, prompt, payload, answer_key)
VALUES (:writing_bank_id, 'WRITING', 'Do you agree that online learning is flexible?',
        '{"task":"Explain your opinion about online learning.","requiredWords":100}', '{}')
RETURNING id AS writing_id \gset

INSERT INTO classes (course_id, name, starts_on, ends_on, mode, capacity)
SELECT :course_id, :'prefix' || '-c' || n, current_date - 1, current_date + 7, 'ONLINE', :class_size
FROM generate_series(1, :classes) AS n;
INSERT INTO class_staff (class_id, user_id, role, assigned_from)
SELECT id, :teacher_id, 'TEACHER', current_date - 1 FROM classes WHERE course_id = :course_id;
INSERT INTO user_course_enrollments (course_id, user_id, status, starts_at, expires_at)
SELECT :course_id, id, 'ACTIVE', now() - interval '1 day', now() + interval '7 days'
FROM users WHERE starts_with(username, :'prefix' || '-s');
INSERT INTO class_members (class_id, course_id, user_id, status, live_key, joined_at)
SELECT c.id, :course_id, u.id, 'ACTIVE', :course_id || ':' || u.id, now()
FROM generate_series(1, :classes * :class_size) AS n
JOIN users u ON u.username = :'prefix' || '-s' || n
JOIN classes c ON c.course_id = :course_id AND c.name = :'prefix' || '-c' || ((n - 1) / :class_size + 1);
INSERT INTO assignments (class_id, bank_id, question_id, question_type, due_at, created_by, reminded_at, live_key)
SELECT id, :writing_bank_id, :writing_id, 'WRITING', now() + interval '2 hours', :teacher_id, now(),
       id || ':q' || :writing_id || ':' || extract(epoch FROM now())::bigint
FROM classes WHERE course_id = :course_id;

COMMIT;
SELECT json_build_object(
    'courseId', :course_id, 'quizBankId', :quiz_bank_id, 'quizId', :quiz_id, 'choiceId', :choice_id,
    'writingId', :writing_id, 'classSize', :class_size, 'classes',
    json_agg(json_build_object('id', c.id, 'assignmentId', a.id)
             ORDER BY substring(c.name FROM '[0-9]+$')::int))
FROM classes c JOIN assignments a ON a.class_id = c.id WHERE c.course_id = :course_id;
