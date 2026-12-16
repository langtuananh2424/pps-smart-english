-- Học viên tự xóa tài khoản kiểu soft delete: dòng users giữ nguyên, status = 'DELETED'.
-- email được thay bằng địa chỉ giữ chỗ để email gốc đăng ký lại được; email gốc giữ ở deleted_email cho nhân sự tra cứu.
ALTER TABLE users ADD COLUMN deleted_at timestamp with time zone;
ALTER TABLE users ADD COLUMN deleted_email varchar(255);
-- Chỉ thêm cột null được, không backfill, nên deploy rolling an toàn.
