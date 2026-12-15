-- HV-GAME-07: huy hiệu học viên đã đạt. Danh mục huy hiệu (tên, cách đạt, ngưỡng) nằm trong cấu hình app.retention.badges,
-- bảng chỉ lưu mã đã đạt, nên đổi tên hay mô tả không cần migration. seen_at null: chưa xem hộp chúc mừng.
CREATE TABLE user_badges (
    user_id    bigint      NOT NULL REFERENCES users (id),
    badge_code varchar(40) NOT NULL,
    earned_at  timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    seen_at    timestamp with time zone,
    PRIMARY KEY (user_id, badge_code)
);

-- HV-GAME-08: học viên chọn ẩn tên trên bảng xếp hạng. Cột mới có mặc định, code cũ không đọc nên deploy rolling an toàn.
ALTER TABLE user_profiles ADD COLUMN leaderboard_hidden boolean NOT NULL DEFAULT FALSE;

-- Bảng xếp hạng cộng XP trong tuần theo created_at
CREATE INDEX ix_xp_events_created_user ON xp_events (created_at, user_id);
