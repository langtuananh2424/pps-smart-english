-- FR-EX-05 · IELTS Academic. Đề, bài đọc, lời thoại và dữ liệu trong bài do dự án tự soạn.
-- Học viên vào bộ qua bài giảng của level L1 đã có sản phẩm. Mỗi số câu chấm tối đa một điểm.
DO $seed$
DECLARE
    reading CONSTANT text := $passage$<p><strong>A.</strong> When the last hardware shop in Mill Lane closed, a residents’ group started lending tools from a cupboard in the library. A drill could be borrowed for three days. Volunteers expected weekend demand to exhaust the supply, yet the busiest collection time turned out to be Wednesday evening, when the library stayed open late.</p><p><strong>B.</strong> Two volunteers investigated late returns. Mara checked the borrowing records and found that large objects were returned late more often than small ones. Ben interviewed borrowers. Several had finished their repairs on time but could not fit a ladder on a bus. In response, the group offered a cargo bicycle on Saturday mornings. Borrowers now reserve it when they book a heavy item.</p><p><strong>C.</strong> The team also tested a repair workshop. Participants first photographed a damaged item, then drew a plan, and finally chose their materials. Attendance was modest, but many visitors later taught a neighbour the same repair. In my view, judging the workshop by attendance alone would miss its most valuable effect. Counting repairs shared with others would give a fairer picture.</p>$passage$;
    transcript CONSTANT text := $transcript$<p>Welcome to the community garden. Meet your guide at the east gate. We start at nine on Saturday. Bring gloves. The north plot is for herbs. The west plot grows beans. The east plot grows onions. The tool shed stands in the south, beside the entrance path.</p>$transcript$;
    spec record;
    course_key bigint;
    level_key bigint;
    topic_key bigint;
    lesson_key bigint;
    bank_key bigint;
    group_key bigint;
    part_key bigint;
    garden_audio bigint;
    garden_plan bigint;
BEGIN
    SELECT id INTO STRICT garden_audio FROM media_assets
    WHERE storage_key = 'demo/pps-curriculum/garden-tour.mp3' AND kind = 'AUDIO' AND status = 'READY';
    SELECT id INTO STRICT garden_plan FROM media_assets
    WHERE storage_key = 'demo/pps-curriculum/garden-plan.webp' AND kind = 'IMAGE' AND status = 'READY';

    FOR spec IN SELECT * FROM (VALUES
        ('pre-ielts', 'READING',  'Đọc hiểu bằng chứng và quan điểm', 'Workshop Reading · True, False, Not Given', 'xPnkb2Gvnmg', 3855, 'The Mill Lane tool library'),
        ('pre-ielts', 'LISTENING','Nghe hướng dẫn và đọc sơ đồ', 'Nghe hội thoại về thời gian và lịch hẹn', '91sCUUVTDV8', 300, 'A visit to the community garden'),
        ('ielts-foundation', 'WRITING', 'Viết về số liệu và chính sách giao thông', 'Workshop Writing · viết đoạn tổng quan', '-vJxxKAvbNg', 3858, 'Travel choices in Oak Ward'),
        ('ielts-foundation', 'SPEAKING','Nói về hành trình và không gian đô thị', 'Từ vựng hội thoại · phương tiện công cộng', 'Fxi4uYmCrPo', 338, 'Getting around your town')
    ) AS s(slug, skill, topic, lesson, video, seconds, title) LOOP
        SELECT c.id, lv.id INTO STRICT course_key, level_key FROM courses c
        JOIN course_levels lv ON lv.course_id = c.id AND lv.code = 'L1' WHERE c.slug = spec.slug;

        UPDATE courses SET is_ielts = true WHERE id = course_key AND NOT is_ielts;

        SELECT id INTO topic_key FROM topics WHERE level_id = level_key AND title = spec.topic;
        IF topic_key IS NULL THEN
            INSERT INTO topics (level_id, title, skill, sort_order, status)
            SELECT level_key, spec.topic, spec.skill, COALESCE(max(sort_order), 0) + 1, 'PUBLISHED'
            FROM topics WHERE level_id = level_key RETURNING id INTO topic_key;
        END IF;
        SELECT id INTO lesson_key FROM lessons WHERE topic_id = topic_key AND title = spec.lesson;
        IF lesson_key IS NULL THEN
            INSERT INTO lessons (topic_id, title, type, video_source, video_ref, duration_sec, sort_order, status)
            VALUES (topic_key, spec.lesson, 'CONNECTIVE_VIDEO', 'YOUTUBE', spec.video, spec.seconds, 1, 'PUBLISHED')
            RETURNING id INTO lesson_key;
        END IF;
        SELECT id INTO bank_key FROM question_banks WHERE lesson_id = lesson_key AND title = spec.title;
        IF FOUND THEN
            -- D-182: nâng bộ cũ (mỗi nhóm một bản sao đoạn/audio) lên cấu trúc Phần; chạy lại không đổi gì.
            IF spec.skill IN ('READING', 'LISTENING') THEN
                SELECT id INTO part_key FROM question_groups WHERE bank_id = bank_key AND sort_order = 1;
                IF spec.skill = 'READING' THEN
                    UPDATE question_groups SET title = 'The tool library' WHERE id = part_key AND title <> 'The tool library';
                    UPDATE question_groups SET part_id = part_key, passage_html = NULL
                    WHERE bank_id = bank_key AND sort_order > 1 AND part_id IS NULL;
                ELSE
                    UPDATE question_groups SET part_id = part_key, audio_asset_id = NULL, transcript_html = NULL
                    WHERE bank_id = bank_key AND sort_order > 1 AND part_id IS NULL;
                END IF;
            END IF;
            CONTINUE;
        END IF;
        INSERT INTO question_banks (topic_id, lesson_id, title, status, mode)
        VALUES (topic_key, lesson_key, spec.title, 'PUBLISHED', 'PRACTICE') RETURNING id INTO bank_key;
        INSERT INTO bank_faqs (bank_id, question, answer)
        VALUES (bank_key, 'Tìm hướng dẫn định dạng và bài mẫu chính thức ở đâu?',
                'IELTS Academic sample test questions — https://ielts.org/take-a-test/preparation-resources/sample-test-questions/academic-test');

        IF spec.skill = 'READING' THEN
            INSERT INTO question_groups (bank_id, sort_order, title, instruction, passage_html, layout)
            VALUES (bank_key, 1, 'The tool library', 'Decide if each statement agrees with the information in the passage.', reading, NULL)
            RETURNING id INTO part_key;
            group_key := part_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 1, 'READING', 'IELTS_TFNG', 'The busiest collection time was at the weekend.',
                 '{"statement":"The busiest collection time was at the weekend."}', '{"value":"FALSE"}', 'Đoạn A phân biệt dự đoán ban đầu với quan sát thực tế vào tối thứ Tư.'),
                (bank_key, group_key, 2, 'READING', 'IELTS_TFNG', 'Borrowers paid a deposit for the cargo bicycle.',
                 '{"statement":"Borrowers paid a deposit for the cargo bicycle."}', '{"value":"NOT_GIVEN"}', 'Đoạn B giải thích cách đặt xe nhưng không đề cập tiền đặt cọc.'),
                (bank_key, group_key, 3, 'READING', 'IELTS_TFNG', 'The first tools were kept in the library.',
                 '{"statement":"The first tools were kept in the library."}', '{"value":"TRUE"}', 'Đoạn A nêu vị trí chiếc tủ đựng dụng cụ.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 2, 'The tool library · opinion', 'Decide whether each statement agrees with the writer’s view.', part_key, NULL)
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 4, 'READING', 'IELTS_YNNG', 'Attendance alone is an adequate measure of the workshop.',
                 '{"statement":"Attendance alone is an adequate measure of the workshop."}', '{"value":"NO"}', 'Ở đoạn C, tác giả nêu nhược điểm của việc chỉ đếm người tham dự.'),
                (bank_key, group_key, 5, 'READING', 'IELTS_YNNG', 'Knowledge passed on after a visit is worth recording.',
                 '{"statement":"Knowledge passed on after a visit is worth recording."}', '{"value":"YES"}', 'Tác giả đề nghị tính cả các trường hợp người tham dự chia sẻ cách sửa chữa.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 3, 'Locate specific information', 'Which paragraph contains the following information?', part_key, '{"kind":"OPTIONS","options":[{"id":"A","text":"Paragraph A"},{"id":"B","text":"Paragraph B"},{"id":"C","text":"Paragraph C"}],"reuse":true}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 6, 'READING', 'IELTS_MATCH_INFO', 'An obstacle unrelated to the repair itself',
                 '{"statement":"An obstacle unrelated to the repair itself"}', '{"option":"B"}', 'Khách hoàn tất sửa chữa nhưng khó chở thang lên xe buýt.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 4, 'Choose a paragraph heading', 'Choose the best heading for the paragraph.', part_key, '{"kind":"OPTIONS","options":[{"id":"i","text":"Why the workshop needs a different measure of success"},{"id":"ii","text":"How to start a new hardware business"},{"id":"iii","text":"A practical answer to transport difficulties"}],"reuse":false}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 7, 'READING', 'IELTS_MATCH_HEADINGS', 'Paragraph C',
                 '{"paragraph":"Paragraph C"}', '{"option":"i"}', 'Ý chính của đoạn C là cách đánh giá tác động của lớp sửa chữa.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 5, 'Match people and methods', 'Who carried out this part of the investigation?', part_key, '{"kind":"OPTIONS","options":[{"id":"M","text":"Mara"},{"id":"B","text":"Ben"},{"id":"N","text":"Neither volunteer"}],"reuse":true}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 8, 'READING', 'IELTS_MATCH_FEATURES', 'Collected first-hand accounts from customers',
                 '{"statement":"Collected first-hand accounts from customers"}', '{"option":"B"}', 'Ben phỏng vấn người mượn. Mara xem hồ sơ.'),
                (bank_key, group_key, 9, 'READING', 'IELTS_MATCH_FEATURES', 'Looked for a pattern in the records',
                 '{"statement":"Looked for a pattern in the records"}', '{"option":"M"}', 'Mara so sánh tần suất trả muộn theo kích thước đồ vật.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 6, 'Complete the argument', 'Choose the ending supported by the passage.', part_key, '{"kind":"OPTIONS","options":[{"id":"A","text":"made it easier to return bulky items."},{"id":"B","text":"provided tools that shops no longer sold."},{"id":"C","text":"replaced the need for booking in advance."}],"reuse":false}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 10, 'READING', 'IELTS_MATCH_ENDINGS', 'Introducing a cargo bicycle',
                 '{"stem":"Introducing a cargo bicycle"}', '{"option":"A"}', 'Chiếc xe được bổ sung để hỗ trợ người mượn vận chuyển đồ cồng kềnh.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 7, 'Complete a sentence', 'Use ONE WORD from the passage.', part_key, NULL)
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 11, 'READING', 'IELTS_SENTENCE', 'The library stayed open late on this day.',
                 '{"before":"Late opening made it convenient to collect tools on","after":"evenings.","maxWords":1}', '{"accepted":["Wednesday"]}', 'Đoạn A cho biết giờ cao điểm rơi vào tối thứ Tư.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 8, 'Complete the findings', 'Use ONE WORD from the passage.', part_key, '{"kind":"TEXT","html":"<p>Access to transport mattered. One object that borrowers struggled to take on a bus was a {item}.</p>"}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 12, 'READING', 'IELTS_SUMMARY', 'A difficult object to transport',
                 '{"slot":"item","maxWords":1}', '{"accepted":["ladder"]}', 'Người mượn nhắc đích danh chiếc thang.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 9, 'Summarise the workshop', 'Select a word to complete the summary.', part_key, '{"kind":"TEXT_BANK","html":"<p>The writer believes the workshop’s impact extends beyond the {visitors} who attend in person.</p>","words":[{"id":"p","text":"participants"},{"id":"b","text":"businesses"},{"id":"d","text":"deposits"}],"reuse":false}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 13, 'READING', 'IELTS_SUMMARY_BANK', 'People attending the workshop',
                 '{"slot":"visitors"}', '{"word":"p"}', 'Người tham gia có thể truyền lại cách sửa cho người khác.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 10, 'Record the lending arrangements', 'Use ONE WORD from the passage.', part_key, '{"kind":"TABLE","title":"Borrowing in Mill Lane","header":["Item","When it is available"],"rows":[["Cargo bicycle","{day} mornings"]]}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 14, 'READING', 'IELTS_TABLE', 'Cargo bicycle schedule',
                 '{"slot":"day","maxWords":1}', '{"accepted":["Saturday"]}', 'Đoạn B nêu lịch cho mượn xe vào sáng thứ Bảy.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 11, 'Follow the repair process', 'Use ONE WORD from the passage.', part_key, '{"kind":"FLOW","steps":["Photograph the damage.","Draw a {drawing}.","Choose the materials."]}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 15, 'READING', 'IELTS_FLOWCHART', 'Planning step',
                 '{"slot":"drawing","maxWords":1}', '{"accepted":["plan"]}', 'Vẽ kế hoạch là bước giữa chụp ảnh và chọn vật liệu.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 12, 'Find a short answer', 'Use NO MORE THAN TWO WORDS from the passage.', part_key, NULL)
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 16, 'READING', 'IELTS_SHORT', 'How long could someone borrow a drill?',
                 '{"question":"How long could someone borrow a drill?","maxWords":2}', '{"accepted":["three days","3 days"]}', 'Quy định được giới thiệu ở đầu đoạn A.');

        ELSIF spec.skill = 'LISTENING' THEN
            INSERT INTO question_groups (bank_id, sort_order, title, instruction, audio_asset_id, transcript_html, layout)
            VALUES (bank_key, 1, 'Garden orientation · planting zones', 'Listen to the guide. Match each crop to its plot.', garden_audio, transcript, '{"kind":"OPTIONS","options":[{"id":"N","text":"North plot"},{"id":"W","text":"West plot"},{"id":"E","text":"East plot"}],"reuse":true}')
            RETURNING id INTO part_key;
            group_key := part_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 1, 'LISTENING', 'IELTS_MATCHING', 'Beans',
                 '{"statement":"Beans"}', '{"option":"W"}', 'Người hướng dẫn nói luống phía tây trồng đậu.'),
                (bank_key, group_key, 2, 'LISTENING', 'IELTS_MATCHING', 'Onions',
                 '{"statement":"Onions"}', '{"option":"E"}', 'Luống phía đông trồng hành.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 2, 'Prepare for the visit', 'Listen and write ONE WORD.', part_key, '{"kind":"NOTE","title":"Before you leave home","lines":[{"html":"<p>Bring {gear} to wear while gardening.</p>"}]}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 3, 'LISTENING', 'IELTS_NOTE', 'Equipment to bring',
                 '{"slot":"gear","maxWords":1}', '{"accepted":["gloves"]}', 'Hướng dẫn viên dặn khách mang găng tay.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 3, 'Complete the booking form', 'Write NO MORE THAN TWO WORDS for each answer.', part_key, '{"kind":"FORM","rows":[{"label":"Activity","value":"Guided garden visit"},{"label":"Meeting point","slot":"gate"},{"label":"Day","slot":"weekday"}]}')
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 4, 'LISTENING', 'IELTS_FORM', 'Where to meet the guide',
                 '{"slot":"gate","maxWords":2}', '{"accepted":["east gate"]}', 'Nhóm tập trung ở cổng phía đông.'),
                (bank_key, group_key, 5, 'LISTENING', 'IELTS_FORM', 'Day of the visit',
                 '{"slot":"weekday","maxWords":1}', '{"accepted":["Saturday"]}', 'Buổi tham quan bắt đầu lúc chín giờ thứ Bảy.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 4, 'Locate facilities on a plan', 'Use the compass on the plan. Choose the correct letter.', part_key, '{"kind":"MAP","title":"Community garden","options":[{"id":"A","x":50,"y":20},{"id":"B","x":23,"y":50},{"id":"C","x":77,"y":50},{"id":"D","x":50,"y":80}]}'::jsonb || jsonb_build_object('assetId', garden_plan))
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 6, 'LISTENING', 'IELTS_MAP', 'The tool shed',
                 '{"label":"Tool shed"}', '{"option":"D"}', 'Nhà kho nằm về phía nam, cạnh lối vào.');

            INSERT INTO question_groups (bank_id, sort_order, title, instruction, part_id, layout)
            VALUES (bank_key, 5, 'Label the planting diagram', 'Write ONE WORD for the crop grown in each marked plot.', part_key, '{"kind":"DIAGRAM","title":"Planting plan","points":[{"slot":"north","x":50,"y":20},{"slot":"west","x":23,"y":50}]}'::jsonb || jsonb_build_object('assetId', garden_plan))
            RETURNING id INTO group_key;
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, group_key, 7, 'LISTENING', 'IELTS_DIAGRAM', 'Crop in the northern plot',
                 '{"slot":"north","description":"Crop in the northern plot","maxWords":1}', '{"accepted":["herbs"]}', 'Luống phía bắc trồng các loại rau thơm.'),
                (bank_key, group_key, 8, 'LISTENING', 'IELTS_DIAGRAM', 'Crop in the western plot',
                 '{"slot":"west","description":"Crop in the western plot","maxWords":1}', '{"accepted":["beans"]}', 'Luống phía tây trồng đậu.');

        ELSIF spec.skill = 'WRITING' THEN
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, NULL, 1, 'WRITING', 'WRITING', 'Task 1 · Travel to work in Oak Ward',
                 '{"task":"The figures show journeys to work by residents of Oak Ward. In 2015, 45% travelled by car, 35% by bus and 20% on foot or by bicycle. In 2025 the corresponding figures were 30%, 40% and 30%. Summarise the main features and make comparisons where relevant. Write at least 150 words.","requiredWords":150,"ieltsTask":"TASK1"}', NULL, NULL),
                (bank_key, NULL, 2, 'WRITING', 'WRITING', 'Task 2 · Funding local transport',
                 '{"task":"Some towns make city buses free to encourage people to leave their cars at home. Others use the same funds to improve the frequency of buses. Discuss both approaches and give your own opinion. Support your ideas with reasons and examples. Write at least 250 words.","requiredWords":250,"ieltsTask":"TASK2"}', NULL, NULL);

        ELSIF spec.skill = 'SPEAKING' THEN
            INSERT INTO questions (bank_id, group_id, sort_order, skill, type, prompt, payload, answer_key, explanation) VALUES
                (bank_key, NULL, 1, 'SPEAKING', 'SPEAKING', 'Part 1 · Daily travel',
                 '{"part":1,"prompt":"How do you usually get to work or school, and why?"}', NULL, NULL),
                (bank_key, NULL, 2, 'SPEAKING', 'SPEAKING', 'Part 2 · A memorable journey',
                 '{"part":2,"prompt":"Describe a journey in your town that you remember well.","cueCard":["where you were going","how you travelled","what happened on the way","and explain why you still remember it"]}', NULL, NULL),
                (bank_key, NULL, 3, 'SPEAKING', 'SPEAKING', 'Part 3 · Designing streets',
                 '{"part":3,"prompt":"How should a city balance the needs of drivers, cyclists and pedestrians when redesigning a street?"}', NULL, NULL);

        END IF;
    END LOOP;
END $seed$;
