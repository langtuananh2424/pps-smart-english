-- D-246: cho xếp lại học viên đã học xong lớp của khóa; mặc định tắt nên hành vi cũ giữ nguyên
ALTER TABLE class_settings ADD COLUMN allow_reassign_completed boolean NOT NULL DEFAULT false;
COMMENT ON COLUMN class_settings.allow_reassign_completed IS 'Cho xếp lại học viên có lớp COMPLETED trong khóa (D-246)';
