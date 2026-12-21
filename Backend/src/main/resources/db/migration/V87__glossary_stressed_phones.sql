-- D-241 (FR-AI-05): chuỗi âm còn số dấu nhấn CMUdict, tách từ bằng " | " ("HH AH0 L OW1"), chỉ để web dựng phiên âm IPA hiển thị
-- (/həˈloʊ/). Cột phones dùng để chấm giữ nguyên. NULL = không biết dấu nhấn (web dựng IPA không dấu nhấn từ phones).
-- Chỉ thêm cột null được, code cũ không đọc nên deploy rolling an toàn. V88 điền cho dòng cũ.
ALTER TABLE lesson_glossary ADD COLUMN stressed_phones varchar(600);
