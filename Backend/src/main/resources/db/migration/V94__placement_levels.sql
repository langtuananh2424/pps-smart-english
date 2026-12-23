CREATE TABLE placement_level_rules (
    id          bigserial PRIMARY KEY,
    bank_id     bigint NOT NULL REFERENCES question_banks (id),
    skill       varchar(20) NOT NULL CHECK (skill IN ('LISTENING', 'READING', 'GRAMMAR')),
    min_percent integer NOT NULL CHECK (min_percent BETWEEN 0 AND 100),
    level       varchar(8) NOT NULL CHECK (level IN ('PRE_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    CONSTRAINT uq_placement_level_rules UNIQUE (bank_id, skill, min_percent)
);

CREATE TABLE placement_level_courses (
    level       varchar(8) PRIMARY KEY CHECK (level IN ('PRE_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    course_id   bigint NOT NULL REFERENCES courses (id)
);

ALTER TABLE placement_attempts ADD COLUMN overall_level varchar(8)
    CHECK (overall_level IN ('PRE_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2'));
