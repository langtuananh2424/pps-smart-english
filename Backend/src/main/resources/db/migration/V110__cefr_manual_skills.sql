-- D-268: Viết, Nói đề CEFR chấm bằng % rồi quy trình độ; bảng CEFR chung là dòng có bank_id trống.
ALTER TABLE placement_manual_grades
    ADD COLUMN percent integer CHECK (percent BETWEEN 0 AND 100),
    ADD COLUMN level varchar(8) CHECK (level IN ('PRE_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2'));

ALTER TABLE placement_level_rules
    ALTER COLUMN bank_id DROP NOT NULL,
    DROP CONSTRAINT placement_level_rules_skill_check,
    ADD CONSTRAINT placement_level_rules_skill_check CHECK (skill IN ('LISTENING', 'READING', 'GRAMMAR', 'WRITING', 'SPEAKING')),
    DROP CONSTRAINT uq_placement_level_rules,
    ADD CONSTRAINT uq_placement_level_rules UNIQUE NULLS NOT DISTINCT (bank_id, skill, min_percent);
