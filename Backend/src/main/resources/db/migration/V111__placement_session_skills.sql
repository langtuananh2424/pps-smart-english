-- D-269: ca thi chọn kỹ năng (trống = đủ); lượt thiếu kỹ năng của đề không có band tổng.
ALTER TABLE placement_links ADD COLUMN skills varchar(100) NULL;
ALTER TABLE placement_attempts ADD COLUMN partial boolean NOT NULL DEFAULT false;
