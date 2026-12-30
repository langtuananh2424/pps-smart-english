-- Cột suy ra được từ bảng cha (khóa của lớp, topic của phần, bộ của nhóm) phải khớp cha: FK ghép để DB tự chặn lệch.
-- Chỉ thêm ràng buộc, không sửa dữ liệu: có dòng lệch thì migration dừng và rollback, không tự đoán bên nào đúng.
ALTER TABLE classes ADD CONSTRAINT uq_classes_id_course UNIQUE (id, course_id);
ALTER TABLE topic_sections ADD CONSTRAINT uq_topic_sections_id_topic UNIQUE (id, topic_id);
ALTER TABLE question_groups ADD CONSTRAINT uq_question_groups_id_bank UNIQUE (id, bank_id);

-- FK ghép thay FK đơn cũ vì topic_id, course_id, bank_id ở các bảng này là NOT NULL
ALTER TABLE class_members
    DROP CONSTRAINT class_members_class_id_fkey,
    ADD CONSTRAINT fk_class_members_class_course FOREIGN KEY (class_id, course_id) REFERENCES classes (id, course_id);

-- SET NULL (section_id): xóa phần chỉ bỏ xếp phần, không đụng topic_id
ALTER TABLE lessons
    DROP CONSTRAINT lessons_section_id_fkey,
    ADD CONSTRAINT fk_lessons_section_topic FOREIGN KEY (section_id, topic_id)
        REFERENCES topic_sections (id, topic_id) ON DELETE SET NULL (section_id);

ALTER TABLE flashcard_sets
    DROP CONSTRAINT flashcard_sets_section_id_fkey,
    ADD CONSTRAINT fk_flashcard_sets_section_topic FOREIGN KEY (section_id, topic_id) REFERENCES topic_sections (id, topic_id);

ALTER TABLE questions
    DROP CONSTRAINT questions_group_id_fkey,
    ADD CONSTRAINT fk_questions_group_bank FOREIGN KEY (group_id, bank_id) REFERENCES question_groups (id, bank_id);

-- Giữ FK đơn cũ: topic_id của bộ có thể null, khi đó FK ghép không kiểm tra
ALTER TABLE question_banks
    ADD CONSTRAINT fk_question_banks_section_topic FOREIGN KEY (section_id, topic_id)
        REFERENCES topic_sections (id, topic_id) ON DELETE SET NULL (section_id);
