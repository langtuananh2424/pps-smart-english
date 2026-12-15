package com.pps.smartenglish.retention.repository;

import com.pps.smartenglish.retention.domain.EarnedBadge;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** HV-GAME-07: huy hiệu đã đạt (user_badges). Mỗi học viên chỉ vài chục dòng nên đọc cả danh sách là an toàn. */
@Repository
public class BadgeRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 5;

    private final JdbcTemplate jdbc;

    BadgeRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
    }

    public List<EarnedBadge> findEarned(long userId) {
        return jdbc.query("select badge_code, earned_at, seen_at from user_badges where user_id = ? order by earned_at, badge_code",
                (rs, i) -> new EarnedBadge(rs.getString(1), rs.getTimestamp(2).toInstant(), instant(rs.getTimestamp(3))), userId);
    }

    /** 1 khi vừa đạt, 0 khi đã có: hai lần xét đồng thời không ném lỗi trùng khóa. */
    public int award(long userId, String code) {
        return jdbc.update("insert into user_badges (user_id, badge_code) values (?, ?) on conflict do nothing", userId, code);
    }

    /** Đánh dấu đã xem mọi huy hiệu chưa xem của chính học viên. */
    public int markSeen(long userId) {
        return jdbc.update("update user_badges set seen_at = current_timestamp where user_id = ? and seen_at is null", userId);
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }
}
