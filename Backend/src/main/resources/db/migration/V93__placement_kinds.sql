ALTER TABLE question_banks ADD COLUMN placement_kind varchar(10) NULL;

UPDATE question_banks SET placement_kind = 'IELTS' WHERE purpose = 'PLACEMENT';

ALTER TABLE question_banks ADD CONSTRAINT chk_question_banks_placement_kind
    CHECK (placement_kind IS NULL OR placement_kind IN ('IELTS', 'CEFR'));

DROP INDEX IF EXISTS uq_question_banks_one_published_placement;
