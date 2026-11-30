-- FR-EX-03/04/10. Âm thanh, hình ảnh, video, câu hỏi và đáp án do dự án tự soạn cho môi trường demo.
DO $$
DECLARE
    unit record;
    topic_key bigint;
    lesson_key bigint;
    bank_key bigint;
    group_key bigint;
    question_key bigint;
    other_group bigint;
    prefix constant text := 'demo/pps-curriculum/';
    station_script constant text := '<p>Good morning. This is a message for passengers going to Lakeside. Take the train from platform two at nine forty. A single ticket costs eight pounds. You can buy tickets at the desk or on the train. Please keep your ticket until you leave the station.</p>';
    short_script constant text := 'Please keep your ticket until you leave the station.';
BEGIN
    FOR unit IN SELECT * FROM (VALUES
        ('begin',              'travel',    'Nghe thông báo tại nhà ga',        'station-listening.mp4', 29),
        ('academic-english-1', 'form',      'Ghi lại thông tin chuyến đi',     'station-listening.mp4', 29),
        ('academic-english-2', 'locked',    'Nghe ép – chọn vé cho hành trình', 'station-listening.mp4', 29),
        ('pre-ielts',          'connect',   'Từ đối lập đến kết quả',          'travel-connectives.mp4', 29),
        ('ielts-foundation',   'reflex',    'Phản xạ nói – một chuyến tàu',    'travel-reflex.mp4', 39)
    ) AS u(slug, kind, title, file_name, seconds)
    LOOP
        SELECT t.id INTO STRICT topic_key FROM topics t
        JOIN course_levels lv ON lv.id=t.level_id JOIN courses c ON c.id=lv.course_id
        WHERE c.slug=unit.slug AND lv.code='L1' AND t.sort_order=1 AND t.is_free_trial;
        IF EXISTS (SELECT 1 FROM question_banks WHERE topic_id=topic_key AND title=unit.title) THEN
            UPDATE lessons l
            SET video_source = 'STORAGE', video_ref = prefix || unit.file_name, duration_sec = unit.seconds
            FROM question_banks b
            WHERE b.topic_id = topic_key AND b.title = unit.title AND b.lesson_id = l.id
                AND l.title = unit.title AND l.video_source = 'YOUTUBE'
                AND l.video_ref IN ('WR9_nsLyaEY', '91sCUUVTDV8', 'Fxi4uYmCrPo');
            CONTINUE;
        END IF;
        -- Mỗi bộ có nút Làm bài riêng trên bài dẫn nhập.
        INSERT INTO lessons (topic_id,type,title,video_source,video_ref,duration_sec,sort_order,status)
        VALUES (topic_key, CASE WHEN unit.kind='reflex' THEN 'REFLEX_VIDEO' ELSE 'CONNECTIVE_VIDEO' END,
                unit.title, 'STORAGE', prefix || unit.file_name,
                unit.seconds, 40, 'PUBLISHED') RETURNING id INTO lesson_key;
        INSERT INTO question_banks (topic_id, lesson_id, title, is_trial, status, playback_mode)
        VALUES (topic_key, lesson_key, unit.title, TRUE, 'PUBLISHED',
                CASE WHEN unit.kind='locked' THEN 'LOCKED' ELSE 'FREE' END)
        RETURNING id INTO bank_key;

        IF unit.kind IN ('travel','form','locked') THEN
            INSERT INTO question_groups (bank_id,sort_order,title,instruction,audio_asset_id,transcript_html)
            SELECT bank_key,1,'At the station','Listen to the station announcement.',id,station_script
            FROM media_assets WHERE storage_key=prefix || 'station-message.mp3' RETURNING id INTO STRICT group_key;
        ELSE
            INSERT INTO question_groups (bank_id,sort_order,title,video_asset_id)
            SELECT bank_key,1,unit.title,id FROM media_assets
            WHERE storage_key=prefix || CASE WHEN unit.kind='reflex' THEN 'travel-reflex.mp4' ELSE 'travel-connectives.mp4' END
            RETURNING id INTO STRICT group_key;
        END IF;

        IF unit.kind='travel' THEN
            -- 10.18–21, 10.24, 10.33 : một thông báo, bốn thao tác nghe hiểu.
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,explanation)
            VALUES (bank_key,group_key,'CONNECTIVE_MCQ',1,'Where are the passengers going?',
                    'Người thông báo nói “passengers going to Lakeside”.') RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id,label,content,is_correct) VALUES
                (question_key,'A','Riverside',false),(question_key,'B','Lakeside',true),(question_key,'C','Parkside',false);

            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,explanation)
            VALUES (bank_key,group_key,'CONNECTIVE_MCQ',2,'Which picture shows the transport in the announcement?',
                    'Thông báo yêu cầu hành khách đi tàu. Hình B là tàu trên đường ray.') RETURNING id INTO question_key;
            INSERT INTO question_media (question_id,asset_id,role,display_size,alt_text,sort_order)
            SELECT question_key,id,'DIAGRAM','FULL','A: bus, B: train on rails, C: bicycle.',1 FROM media_assets
            WHERE storage_key=prefix || 'travel-options.webp';
            INSERT INTO question_choices (question_id,label,content,is_correct) VALUES
                (question_key,'A','Picture A',false),(question_key,'B','Picture B',true),(question_key,'C','Picture C',false);

            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,explanation)
            VALUES (bank_key,group_key,'CHOICE_MULTI',3,'Where can passengers buy tickets? Choose two answers.',
                    '{"scoring":"ALL"}','Có hai nơi bán vé là quầy vé và trên tàu.') RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id,label,content,is_correct) VALUES
                (question_key,'A','At the desk',true),(question_key,'B','At the café',false),
                (question_key,'C','On the train',true),(question_key,'D','At the car park',false);

            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,answer_key,explanation)
            VALUES (bank_key,group_key,'FILL_TEXT',4,'Which platform does the train leave from? Write a number or one word.',
                    '{"maxWords":1}','{"accepted":["2","two"]}','“Platform two” là sân ga số 2.');
        ELSIF unit.kind='form' THEN
            -- 10.22, 10.23, 10.34 : điền phiếu, tải bản ghi, chép chính tả.
            UPDATE question_groups SET layout='{"kind":"FORM","rows":[{"label":"Destination","value":"Lakeside"},{"label":"Departure time","slot":"time"},{"label":"Single fare in pounds","slot":"fare"}]}'
            WHERE id=group_key;
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,answer_key,explanation) VALUES
                (bank_key,group_key,'LISTEN_FORM',1,'Complete the departure time.','{"slot":"time","maxWords":2}',
                 '{"accepted":["9:40","09:40","9.40","09.40","nine forty"]}','“At nine forty” nghĩa là 9 giờ 40.'),
                (bank_key,group_key,'LISTEN_FORM',2,'Write the price of a single ticket.','{"slot":"fare","maxWords":1}',
                 '{"accepted":["8","eight"]}','Từ “single” chỉ vé một chiều và giá được đọc là “eight pounds”.');
            INSERT INTO question_groups (bank_id,sort_order,title,instruction,audio_asset_id,transcript_html)
            SELECT bank_key,2,'A reminder for passengers','Listen to the final reminder.',id,'<p>' || short_script || '</p>'
            FROM media_assets WHERE storage_key=prefix || 'dictation.mp3' RETURNING id INTO STRICT other_group;
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,answer_key,explanation)
            VALUES (bank_key,other_group,'DICTATION',3,'Write the complete sentence you hear.',
                    '{"maxWords":12}',jsonb_build_object('accepted',jsonb_build_array(short_script)),
                    '“Until” nối yêu cầu giữ vé với thời điểm rời ga.');
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload)
            VALUES (bank_key,other_group,'LISTEN_RECORD',4,'Record the reminder in your own voice.',
                    '{"prompt":"Repeat the reminder clearly, including the words ticket and station.","maxSeconds":30}');
        ELSIF unit.kind='locked' THEN
            -- 10.25 : không để lời giải hay transcript xuất hiện trong đề.
            INSERT INTO forced_listening_rules (scope_key,bank_id,play_limit,pass_pct_total,hint_every_n,wrong_threshold)
            VALUES ('B:' || bank_key,bank_key,3,70,3,3);
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,answer_key,transcript_excerpt,explanation)
            VALUES (bank_key,group_key,'FILL_TEXT',1,'Write the destination.','{"maxWords":1}',
                    '{"accepted":["Lakeside"]}','This is a message for passengers going to Lakeside.','Lakeside là điểm đến.'),
                   (bank_key,group_key,'FILL_TEXT',2,'How many pounds does the single ticket cost?','{"maxWords":1}',
                    '{"accepted":["8","eight"]}','A single ticket costs eight pounds.','Nghe cụm “eight pounds”.');
        ELSIF unit.kind='connect' THEN
            -- 10.32 : video giải thích but/so bằng hai loại vé; câu hỏi chỉ mở khi xem đủ.
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,explanation)
            VALUES (bank_key,group_key,'VIDEO_CONNECTIVE',1,'The traveller plans to come back, ___ a return ticket makes sense.',
                    '{"multiple":false}','“So” nối lý do quay về với kết quả là chọn vé khứ hồi.') RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id,label,content,is_correct) VALUES
                (question_key,'A','but',false),(question_key,'B','so',true),(question_key,'C','or',false);
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload,explanation)
            VALUES (bank_key,group_key,'VIDEO_CONNECTIVE',2,'Which sentence contrasts the ticket prices?',
                    '{"multiple":false}','“But” làm nổi bật sự khác nhau giữa hai mức giá.') RETURNING id INTO question_key;
            INSERT INTO question_choices (question_id,label,content,is_correct) VALUES
                (question_key,'A','A single costs £8, but a return costs £14.',true),
                (question_key,'B','I need a return, so I pay £14.',false),
                (question_key,'C','Buy a ticket before boarding.',false);
        ELSE
            -- 10.28–31 : mốc dừng nằm trong khoảng lặng sau từng lời nhắc của người nói.
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload) VALUES
                (bank_key,group_key,'VIDEO_SHORT',1,'Where is the train going?',
                 '{"at":6,"prompt":"Where is the train going? Answer in one sentence.","maxSeconds":30}'),
                (bank_key,group_key,'VIDEO_CUE',2,'Describe a train journey you remember.',
                 '{"at":16,"prompt":"Describe a train journey you remember.","cue":"Say where you went, who travelled with you, and what happened.","maxSeconds":60}'),
                (bank_key,group_key,'VIDEO_DISCUSS',3,'Why might a town improve its train service?',
                 '{"at":23,"prompt":"Why might a town improve its train service?","instruction":"Give one reason and explain how it would affect local people.","maxSeconds":60}');
            INSERT INTO questions (bank_id,group_id,type,sort_order,prompt,payload)
            VALUES (bank_key,group_key,'VIDEO_PICTURE',4,'Describe the information on the departure board.',
                    '{"at":32,"prompt":"Describe two details on the board and explain how each helps passengers plan their trip.","maxSeconds":60}') RETURNING id INTO question_key;
            INSERT INTO question_media (question_id,asset_id,role,display_size,alt_text,sort_order)
            SELECT question_key,id,'DIAGRAM','FULL','Lakeside departure board with platform, time and two fares.',1
            FROM media_assets WHERE storage_key=prefix || 'station-board.webp';
        END IF;
    END LOOP;
END $$;
