package com.pps.smartenglish.retention.repository;

import com.pps.smartenglish.retention.dto.LeaderboardDtos.ClassOption;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * HV-GAME-08: XP trong một khoảng thời gian, cộng từ sổ cái xp_events (không thêm bảng tổng hợp nên không lệch số).
 * Chỉ học viên (vai STUDENT) có tài khoản đang hoạt động; tài khoản bị khóa hay đã xóa không lên bảng.
 * Câu SQL ghép từ hằng trong lớp này, giá trị luôn đi qua tham số.
 */
@Repository
public class LeaderboardRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 5;

    private static final String ELIGIBLE = """
             join users u on u.id = e.user_id and u.status = 'ACTIVE'
             where e.created_at >= ? and e.created_at < ?
               and exists (select 1 from user_roles ur join roles r on r.id = ur.role_id
                           where ur.user_id = e.user_id and r.code = 'STUDENT')
            """;
    private static final String IN_CLASS = """
               and exists (select 1 from class_members m where m.user_id = e.user_id and m.class_id = ? and m.status = 'ACTIVE')
            """;

    /** Một dòng bảng xếp hạng: tên hiển thị, cờ ẩn tên, XP trong kỳ và tổng XP (để ra danh hiệu). */
    public record Row(long userId, String displayName, boolean hidden, long periodXp, long totalXp) {}

    private final JdbcTemplate jdbc;

    LeaderboardRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
    }

    /** limit người XP cao nhất trong [from, to); classId null = toàn hệ thống. Bằng XP thì người có mã nhỏ hơn đứng trước. */
    public List<Row> top(Instant from, Instant to, Long classId, int limit) {
        List<Object> args = args(from, to, classId);
        args.add(limit);
        return jdbc.query("""
                select e.user_id, p.display_name, p.leaderboard_hidden, sum(e.xp) as period_xp, p.xp
                from xp_events e
                join user_profiles p on p.user_id = e.user_id
                """ + ELIGIBLE + (classId == null ? "" : IN_CLASS) + """
                group by e.user_id, p.display_name, p.leaderboard_hidden, p.xp
                order by period_xp desc, e.user_id
                limit ?
                """,
                (rs, i) -> new Row(rs.getLong(1), rs.getString(2), rs.getBoolean(3), rs.getLong(4), rs.getLong(5)),
                args.toArray());
    }

    /** XP của một người trong kỳ; 0 nếu người đó không thuộc phạm vi xếp hạng. */
    public long periodXp(long userId, Instant from, Instant to, Long classId) {
        List<Object> args = args(from, to, classId);
        args.add(userId);
        Long v = jdbc.queryForObject("select coalesce(sum(e.xp), 0) from xp_events e" + ELIGIBLE
                + (classId == null ? "" : IN_CLASS) + " and e.user_id = ?", Long.class, args.toArray());
        return v == null ? 0 : v;
    }

    /** Số người có XP trong kỳ lớn hơn xp: hạng = số này + 1 (cùng XP cùng hạng). */
    public long countAhead(long xp, Instant from, Instant to, Long classId) {
        List<Object> args = args(from, to, classId);
        args.add(xp);
        Long v = jdbc.queryForObject("select count(*) from (select e.user_id from xp_events e" + ELIGIBLE
                + (classId == null ? "" : IN_CLASS) + " group by e.user_id having sum(e.xp) > ?) ahead", Long.class, args.toArray());
        return v == null ? 0 : v;
    }

    public boolean hidden(long userId) {
        Boolean v = jdbc.query("select leaderboard_hidden from user_profiles where user_id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, userId);
        return Boolean.TRUE.equals(v);
    }

    public int setHidden(long userId, boolean hidden) {
        return jdbc.update("update user_profiles set leaderboard_hidden = ?, updated_at = current_timestamp where user_id = ?",
                hidden, userId);
    }

    /** Lớp học viên đang học (thành viên ACTIVE), để chọn bảng xếp hạng trong lớp. */
    public List<ClassOption> activeClasses(long userId) {
        return jdbc.query("""
                select c.id, c.name from class_members m join classes c on c.id = m.class_id
                where m.user_id = ? and m.status = 'ACTIVE'
                order by m.joined_at desc, c.id desc
                limit 20
                """, (rs, i) -> new ClassOption(rs.getLong(1), rs.getString(2)), userId);
    }

    private static List<Object> args(Instant from, Instant to, Long classId) {
        List<Object> args = new ArrayList<>(List.of(Timestamp.from(from), Timestamp.from(to)));
        if (classId != null) {
            args.add(classId);
        }
        return args;
    }
}
