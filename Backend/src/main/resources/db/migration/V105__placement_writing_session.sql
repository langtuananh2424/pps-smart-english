-- D-262: ca đã thi Viết, giữ nguyên khi khách chọn ca khác để thi lại Nói. Trống với lượt cũ: dùng session_id.
ALTER TABLE placement_attempts ADD COLUMN writing_session_id bigint REFERENCES placement_sessions (id);
