-- D-193 (4), FR-EX-01: CONNECTIVE_MCQ chỉ dành cho câu chọn từ nối. Câu chọn một đáp án khác đổi sang MCQ.
-- Seed mới đã ghi MCQ; bước này sửa bank demo đã nạp. Chạy lại nhiều lần vẫn cho cùng kết quả.
-- Giữ nguyên: câu có bài làm, câu nhập từ file import, câu mà mọi đáp án đều là từ nối.
UPDATE questions q SET type = 'MCQ', updated_at = CURRENT_TIMESTAMP
WHERE q.type = 'CONNECTIVE_MCQ'
  AND q.import_batch_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM student_answers a WHERE a.question_id = q.id)
  AND NOT EXISTS (SELECT 1 FROM attempt_question_checks c WHERE c.question_id = q.id)
  AND NOT (
      EXISTS (SELECT 1 FROM question_choices c WHERE c.question_id = q.id)
      AND NOT EXISTS (
          SELECT 1 FROM question_choices c
          WHERE c.question_id = q.id
            AND lower(trim(c.content)) NOT IN (
                'therefore', 'nevertheless', 'moreover', 'for instance', 'for example', 'as a result',
                'in contrast', 'besides', 'but', 'because', 'so', 'although', 'however', 'furthermore',
                'in addition', 'consequently', 'whereas', 'while', 'despite', 'instead', 'otherwise',
                'thus', 'since', 'and', 'or', 'on the other hand', 'in conclusion', 'then', 'next', 'finally')
      )
  );
