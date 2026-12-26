-- FR-RET-02, HV-GAME-01: ghi lượt làm bài đã sinh XP để màn kết quả báo "+10 XP" đúng lượt đó.
-- XP bài tập vẫn chống trùng theo (user, source, ref) như cũ; attempt_id chỉ để tra cứu, null với XP bài giảng và dòng cũ.
-- Chỉ thêm cột null được, không backfill, nên deploy rolling an toàn.
ALTER TABLE xp_events ADD COLUMN attempt_id bigint;

CREATE INDEX ix_xp_events_user_attempt ON xp_events (user_id, attempt_id) WHERE attempt_id IS NOT NULL;
