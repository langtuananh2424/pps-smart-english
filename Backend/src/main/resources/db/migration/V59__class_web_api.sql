-- D-180, FR-SES-01..04, FR-CLS-03: ghi chú buổi/điểm danh, nhãn "đã đổi", người thực hiện vào/rời lớp. Chỉ thêm cột null hoặc có mặc định.
ALTER TABLE class_sessions ADD COLUMN note varchar(500);
ALTER TABLE class_sessions ADD COLUMN changed boolean NOT NULL DEFAULT false;
ALTER TABLE class_sessions ADD COLUMN prev_starts_at timestamp with time zone;
ALTER TABLE class_sessions ADD COLUMN prev_ends_at timestamp with time zone;
ALTER TABLE attendance_marks ADD COLUMN note varchar(500);
ALTER TABLE attendance_changes ADD COLUMN old_note varchar(500);
ALTER TABLE attendance_changes ADD COLUMN new_note varchar(500);
ALTER TABLE class_members ADD COLUMN joined_by bigint REFERENCES users (id);
ALTER TABLE class_members ADD COLUMN left_by bigint REFERENCES users (id);
