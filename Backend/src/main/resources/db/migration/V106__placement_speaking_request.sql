-- D-263: khách xin thi Nói ngay; giáo viên duyệt (mời) hoặc hẹn lại.
ALTER TABLE placement_attempts ADD COLUMN speaking_requested_at timestamptz;
ALTER TABLE placement_attempts ADD COLUMN speaking_declined_at timestamptz;
