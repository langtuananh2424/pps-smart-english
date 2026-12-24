-- D-259: unit học viên đã mở được theo tiến độ thì giữ mở, kể cả khi unit trước có thêm nội dung.
CREATE TABLE unit_openings (
    user_id bigint NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    topic_id bigint NOT NULL REFERENCES topics (id) ON DELETE CASCADE,
    opened_at timestamptz NOT NULL DEFAULT current_timestamp,
    PRIMARY KEY (user_id, topic_id)
);

CREATE INDEX idx_unit_openings_topic ON unit_openings (topic_id);
