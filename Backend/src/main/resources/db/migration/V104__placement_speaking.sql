-- D-262 đợt 3, FR-TEST-01/02: thi Nói. Chỉ thêm, cột mới cho phép trống hoặc có mặc định nên bản đang chạy vẫn ghi được.
-- CHECK skill của placement_manual_grades đã nhận SPEAKING từ V103.
ALTER TABLE placement_sessions ADD COLUMN room_url varchar(500);
ALTER TABLE placement_attempts ADD COLUMN has_speaking boolean NOT NULL DEFAULT false;
ALTER TABLE placement_attempts ADD COLUMN speaking_invited_at timestamptz;
ALTER TABLE placement_attempts ADD COLUMN speaking_room_url varchar(500);
ALTER TABLE placement_attempts ADD COLUMN speaking_absent_at timestamptz;
ALTER TABLE placement_attempts ADD COLUMN speaking_retake boolean NOT NULL DEFAULT false;
