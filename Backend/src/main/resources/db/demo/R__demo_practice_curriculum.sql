-- FR-EX-01..04: nội dung tự soạn cho năm khóa demo. Đoạn đọc và số liệu đều giả lập.
-- Mỗi bank mới được tạo cùng toàn bộ câu trong một giao dịch. Giữ nguyên bài đã có lịch sử làm.
DO $seed$
DECLARE
    unit record;
    entry record;
    q jsonb;
    topic_key bigint;
    lesson_key bigint;
    bank_key bigint;
    group_key bigint;
    question_key bigint;
    board_key bigint;
BEGIN
    FOR unit IN SELECT * FROM (VALUES
        ('begin', 'Ngày đầu tại trung tâm tiếng Anh', 'Welcome to Hill Street Centre',
         '<p>Hello! My name is Noor. I study English at Hill Street Centre on Tuesdays. My class starts at nine. Our teacher is Ben. Today I have a notebook and a blue pen in my bag.</p>',
         'Chú ý các từ đi với “I” và tìm chi tiết ngay trong lời giới thiệu của Noor.',
         'https://dictionary.cambridge.org/dictionary/english/notebook', $content$[
          {"type":"CONNECTIVE_MCQ","prompt":"What is the most natural way for Noor to introduce herself to a new classmate?",
           "choices":[["See you next week.",false,"Đây là lời chào khi chia tay."],["Hello, I am Noor.",true,"Câu chào kèm tên người nói."],["That is our teacher.",false,"Câu này giới thiệu người khác."]],
           "why":"Khi gặp lần đầu, có thể chào rồi nói “I am …” hoặc “My name is …”.","hint":"Hãy chọn câu có cả lời chào và tên của người nói."},
          {"type":"CHOICE_MULTI","prompt":"Which TWO things does Noor have in her bag today?",
           "payload":{"scoring":"ALL"},"choices":[["A notebook",true],["A key",false],["A blue pen",true],["A phone",false]],
           "why":"Câu cuối của Noor liệt kê một quyển vở và một cây bút xanh."},
          {"type":"TRUE_FALSE","prompt":"Noor has her English class on Fridays.",
           "payload":{"options":["TRUE","FALSE"]},"key":{"answer":"FALSE"},"why":"Noor nói “on Tuesdays” nghĩa là vào thứ Ba."},
          {"type":"FILL_TEXT","prompt":"Write the first name of Noor’s teacher.",
           "payload":{"maxWords":1},"key":{"accepted":["Ben"]},"why":"Trong câu “Our teacher is Ben”, Ben là tên riêng của giáo viên."},
          {"type":"WORD_BANK","prompt":"Help Noor write two sentences about her class.",
           "payload":{"text":"I {a} in the morning. My lessons {b} at nine.","blanks":["a","b"],"words":["start","study","starts","studies"]},
           "key":{"blanks":{"a":"study","b":"start"}},"why":"“I study” diễn tả việc học. Chủ ngữ số nhiều “my lessons” đi với “start”."},
          {"type":"LETTER_ORDER","prompt":"Put the letters in order. You use this to write in a notebook.",
           "payload":{"letters":[{"id":"e","ch":"e"},{"id":"n","ch":"n"},{"id":"p","ch":"p"}]},"key":{"word":"pen"},"why":"P-E-N tạo thành “pen”, nghĩa là bút."},
          {"type":"SPEAKING","prompt":"Introduce yourself to a student you have just met.",
           "payload":{"part":1,"prompt":"Say your name, where you live, and one thing you enjoy learning.","maxSeconds":60}}
         ]$content$),
        ('academic-english-1', 'Mua vé đi Lakeside', 'At the station',
         '<p>Eva and her brother want to visit Lakeside on Saturday morning. They will return the same evening. Eva checks the board before going to the ticket desk.</p>',
         'Xem hướng đi, giờ khởi hành và loại vé trên bảng. “Single” là vé một chiều, “return” là vé khứ hồi.',
         'https://dictionary.cambridge.org/dictionary/english/fare', $content$[
          {"type":"FILL_TEXT","board":true,"prompt":"Read the board. Which platform does Eva need? Write the number.",
           "payload":{"maxWords":1},"key":{"accepted":["2","two"]},"why":"Bảng ghi Platform 2 bên cạnh chuyến đi Lakeside."},
          {"type":"CONNECTIVE_MCQ","board":true,"prompt":"Eva wants to travel to Lakeside and back. How much should she pay for one return ticket?",
           "choices":[["£8",false,"Đây là giá vé một chiều."],["£14",true,"Đây là giá được ghi cạnh loại vé Return."],["£16",false,"Đây là tổng của hai vé một chiều."]],
           "why":"Một vé khứ hồi có giá £14, thấp hơn hai vé một chiều cộng lại."},
          {"type":"FILL_TEXT","board":true,"prompt":"Copy the departure time from the board. Use the 24-hour clock.",
           "key":{"accepted":["09:40","9:40","09.40","9.40"]},"why":"Bảng chỉ giờ khởi hành 09:40."},
          {"type":"CONNECTIVE_CLOZE","prompt":"Complete Eva’s travel notes with one word in each gap.",
           "payload":{"text":"We want to travel early {a} we have a morning appointment. The single ticket costs less, {b} we also need to come home.","blanks":["a","b"]},
           "key":{"blanks":{"a":["because","since","as"],"b":["but","yet"]}},"why":"Chỗ đầu giới thiệu lý do. Chỗ sau đối chiếu giá một chiều với nhu cầu đi về."},
          {"type":"GRAMMAR_BUILD","tag":"OTHER_COMMON","prompt":"Put the blocks in order to ask the ticket seller about the departure time.",
           "payload":{"blocks":[{"id":"c","text":"the train"},{"id":"a","text":"What time"},{"id":"d","text":"leave?"},{"id":"b","text":"does"}]},
           "key":{"order":["a","b","c","d"]},"why":"Dùng What time + does + chủ ngữ số ít + động từ nguyên mẫu."}
         ]$content$),
        ('academic-english-2', 'Chọn đường đến trường', 'Four ways to college',
         '<p><strong>A · City bus.</strong> The first bus arrives before morning classes. Tickets are cheap, but the trip often takes longer in the rain.</p><p><strong>B · Cycle path.</strong> The riverside path is free to use. Riders can leave bicycles inside the college gates.</p><p><strong>C · Train.</strong> This is the fastest option for students from outside town. The station is a ten-minute walk from college.</p><p><strong>D · Shared car.</strong> Three neighbours share the petrol cost. They must agree on one departure time each day.</p>',
         'Đọc bốn phương án trước, rồi so thông tin về chi phí, thời gian và nơi xuất phát.',
         'https://dictionary.cambridge.org/dictionary/english/commute', $content$[
          {"type":"CONNECTIVE_MCQ","prompt":"Which option suits a cyclist looking for a place to leave a bicycle on campus?",
           "choices":[["A · City bus",false],["B · Cycle path",true],["C · Train",false],["D · Shared car",false]],
           "why":"Đoạn B nói người đi xe đạp có thể để xe bên trong cổng trường."},
          {"type":"MATCH_OPTIONS","prompt":"Choose the word that fits each description. The other words are distractors.",
           "payload":{"items":[{"id":"1","text":"The money passengers pay for a ride."},{"id":"2","text":"The journey people make regularly between home and work."},{"id":"3","text":"The time when a vehicle leaves."}],
             "options":[{"id":"a","text":"station"},{"id":"b","text":"fare"},{"id":"c","text":"exit"},{"id":"d","text":"commute"},{"id":"e","text":"path"},{"id":"f","text":"ticket office"},{"id":"g","text":"departure"},{"id":"h","text":"petrol"},{"id":"i","text":"platform"},{"id":"j","text":"gate"}]},
           "key":{"matches":{"1":"b","2":"d","3":"g"}},"why":"Fare là giá vé, commute là hành trình đi làm thường lệ, departure chỉ sự khởi hành."},
          {"type":"FILL_TEXT","prompt":"Complete the summary with ONE word from paragraph D. The neighbours split the cost of ___.",
           "payload":{"maxWords":1},"key":{"accepted":["petrol"]},"why":"“Split the cost” tương đương “share the cost”. Khoản tiền họ chia là tiền xăng."},
          {"type":"TRUE_FALSE","prompt":"Students taking the train still need to walk after they reach the station.",
           "payload":{"options":["TRUE","FALSE"]},"key":{"answer":"TRUE"},"why":"Đoạn C nói từ ga đến trường phải đi bộ mười phút."},
          {"type":"CONNECTIVE_MATCH","prompt":"Match each opening to a logical ending.",
           "payload":{"left":[{"id":"1","text":"Although cycling costs nothing,"},{"id":"2","text":"The train is fast,"},{"id":"3","text":"The neighbours save money"}],
             "right":[{"id":"c","text":"because they share the petrol bill."},{"id":"a","text":"some students prefer a dry seat on the bus."},{"id":"b","text":"but the station is not on campus."}]},
           "key":{"pairs":{"1":"a","2":"b","3":"c"}},"why":"Although và but diễn đạt tương phản. Because giải thích nguyên nhân tiết kiệm được tiền."}
         ]$content$),
        ('pre-ielts', 'Đọc báo cáo của thư viện', 'A six-week trial',
         '<p>In March, Willow Library tested a quiet study room for six weeks. The room opened at eight on weekdays. A volunteer recorded how many seats were occupied at nine each morning. The average rose from six in the first week to twelve in the last. No figures were collected after lunch.</p><p>Some visitors wanted a separate discussion area. Although staff welcomed the idea, the building had no spare room. The manager agreed to keep the quiet room open for another month and to ask visitors about afternoon use.</p>',
         'Để kiểm tra một kết luận, xác định nhóm được quan sát và thời điểm thu thập số liệu.',
         'https://dictionary.cambridge.org/dictionary/english/trial', $content$[
          {"type":"FILL_TEXT","prompt":"How many weeks did the initial trial last? Give a number.",
           "key":{"accepted":["6","six"]},"why":"“For six weeks” mô tả độ dài đợt thử nghiệm đầu tiên."},
          {"type":"FILL_TEXT","prompt":"Complete the note with ONE word from the report. A ___ counted occupied seats.",
           "payload":{"maxWords":1},"key":{"accepted":["volunteer"]},"why":"Việc ghi lại số ghế có người ngồi do một tình nguyện viên thực hiện."},
          {"type":"CONNECTIVE_MCQ","prompt":"Which conclusion is supported by the observations?",
           "choices":[["The afternoon was the most popular time.",false],["The whole library had twice as many visitors by the end.",false],["More seats were occupied at nine in the final week than in the first.",true],["Every seat was occupied at nine.",false]],
           "why":"Số ghế trung bình có người ngồi lúc chín giờ tăng từ 6 lên 12. Dữ liệu chỉ mô tả phòng học tại thời điểm đó."},
          {"type":"GRAMMAR_IDENTIFY","tag":"DUMMY_SUBJECT","prompt":"Tap the introductory subject in this sentence twice, then choose the label for a dummy subject.",
           "payload":{"tokens":["It","was","useful","to","count","occupied","seats","."]},
           "key":{"spans":[{"start":0,"end":0,"element":"DUMMY_SUBJECT"}]},"why":"“It” ở đầu câu giữ vị trí chủ ngữ, còn nội dung được đánh giá là hành động đếm ghế."},
          {"type":"CONNECTIVE_REWRITE","prompt":"Join the two statements with although. Keep both main ideas.",
           "payload":{"sentence":"Staff welcomed the proposal. The library had no spare room.","requiredWord":"although"},
           "key":{"acceptedAnswers":["Although staff welcomed the proposal, the library had no spare room.","The library had no spare room although staff welcomed the proposal."]},
           "why":"Mệnh đề sau although nhượng bộ rằng nhân viên ủng hộ đề xuất dù thiếu phòng."},
          {"type":"GRAMMAR_SPOT_FIX","tag":"PASSIVE","prompt":"Identify and correct the error in the passive verb.",
           "payload":{"tokens":["No","figures","were","collect","after","lunch","."]},
           "key":{"position":3,"corrections":["collected"]},"why":"Thì quá khứ ở thể bị động có dạng were + quá khứ phân từ collected."}
         ]$content$),
        ('ielts-foundation', 'Đánh giá chính sách giao thông', 'A town considers cheaper bus travel',
         '<p>A town is considering spending its transport budget on cheaper bus tickets. Some residents support the plan because travelling to work is expensive. Others say buses already fill up before reaching their stop and would prefer more frequent services.</p>',
         'Khi trình bày quan điểm, nêu ai được lợi, vấn đề nào còn tồn tại và một ví dụ cụ thể.',
         'https://ielts.org/take-a-test/preparation-resources/sample-test-questions/academic-test', $content$[
          {"type":"CONNECTIVE_MCQ","prompt":"Which sentence gives a counterargument to the proposed fare reduction?",
           "choices":[["Lower fares could reduce commuting costs.",false],["A lower fare would not help someone who cannot board a full bus.",true],["Regular passengers would save money each week.",false]],
           "why":"Phương án thứ hai chỉ ra hạn chế của giảm giá khi xe đã đầy."},
          {"type":"GRAMMAR_REWRITE","tag":"PASSIVE","prompt":"Rewrite the sentence in the passive, beginning with Bus fares.",
           "payload":{"sentence":"The council could reduce bus fares.","requiredElement":"PASSIVE"},
           "key":{"acceptedAnswers":["Bus fares could be reduced by the council.","Bus fares could be reduced."]},"why":"Thể bị động với động từ khuyết thiếu có dạng could + be + reduced."},
          {"type":"WRITING","prompt":"Should the town spend its transport budget on lower fares or more frequent services?",
           "payload":{"ieltsTask":"TASK2","requiredWords":250,"task":"Some people think towns should reduce the price of bus travel. Others believe the same money should pay for more frequent buses. Discuss both views and give your own opinion. Support your answer with reasons and relevant examples. Write at least 250 words."}},
          {"type":"SPEAKING","prompt":"Describe a journey on public transport that you remember well.",
           "payload":{"part":2,"prompt":"Describe a journey on public transport that you remember well.","cueCard":["Say where you went and why.","Describe the form of transport you used.","Explain what made this journey memorable."],"maxSeconds":120}},
          {"type":"SPEAKING","prompt":"How could a town tell whether a cheaper bus service really helps residents?",
           "payload":{"part":3,"prompt":"How could a town tell whether a cheaper bus service really helps residents? Explain what information it should collect and why.","maxSeconds":90}}
         ]$content$)
    ) AS units(slug, title, passage_title, passage, tip, source, content)
    LOOP
        SELECT t.id INTO STRICT topic_key FROM topics t
        JOIN course_levels l ON l.id=t.level_id JOIN courses c ON c.id=l.course_id
        WHERE c.slug=unit.slug AND l.code='L1' AND t.sort_order=2;
        IF EXISTS (SELECT 1 FROM question_banks WHERE topic_id=topic_key AND title=unit.title) THEN
            CONTINUE;
        END IF;
        SELECT id INTO lesson_key FROM lessons WHERE topic_id=topic_key AND status='PUBLISHED'
        ORDER BY sort_order,id LIMIT 1;
        INSERT INTO question_banks (topic_id,lesson_id,title,status)
        VALUES (topic_key,lesson_key,unit.title,'PUBLISHED') RETURNING id INTO bank_key;
        INSERT INTO question_groups (bank_id,title,passage_html,sort_order)
        VALUES (bank_key,unit.passage_title,unit.passage,1) RETURNING id INTO group_key;
        INSERT INTO bank_faqs (bank_id,sort_order,question,answer) VALUES
            (bank_key,1,'Tôi nên chú ý điều gì khi làm bài?',unit.tip),
            (bank_key,2,'Tôi có thể tham khảo thêm ở đâu?',unit.source);

        FOR entry IN SELECT * FROM jsonb_array_elements(unit.content::jsonb) WITH ORDINALITY AS list(body,position)
        LOOP
            q := entry.body;
            INSERT INTO questions (bank_id,group_id,type,prompt,payload,answer_key,explanation,sort_order)
            VALUES (bank_key,group_key,q->>'type',q->>'prompt',q->'payload',q->'key',q->>'why',entry.position)
            RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id,label,content,is_correct,explanation)
            SELECT question_key,chr(64+pos::int),opt->>0,(opt->>1)::boolean,opt->>2
            FROM jsonb_array_elements(q->'choices') WITH ORDINALITY AS opts(opt,pos);
            IF q ? 'tag' THEN
                INSERT INTO question_grammar_tags (question_id,grammar_element_id)
                SELECT question_key,id FROM grammar_elements WHERE code=q->>'tag';
            END IF;
            IF q ? 'hint' THEN
                INSERT INTO question_hints (question_id,sort_order,content) VALUES (question_key,1,q->>'hint');
            END IF;
            IF q ? 'board' THEN
                SELECT id INTO STRICT board_key FROM media_assets
                WHERE storage_key='demo/pps-curriculum/station-board.webp' AND kind='IMAGE' AND status='READY';
                INSERT INTO question_media (question_id,asset_id,role,display_size,alt_text,sort_order)
                VALUES (question_key,board_key,'DIAGRAM','LG','Bảng ga: Lakeside, platform 2, departure 09:40, single £8, return £14.',1);
            END IF;
        END LOOP;
    END LOOP;
END $seed$;
