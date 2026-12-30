package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.CefrLevel;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Hàng chờ chấm: mỗi dòng là một kỹ năng chấm tay của một lượt (17.5). */
@Repository
public class AdminPlacementGradingRepository {

    public record Row(long attemptId, String skill, String fullName, String phone, long testId, Long sessionId, String sessionName,
                      Instant submittedAt, Long graderId, BigDecimal band, Instant gradedAt, boolean inRoom, Integer percent, CefrLevel level) {}

    private static final String FROM = " FROM placement_attempts a"
            + " JOIN placement_manual_grades g ON g.attempt_id = a.id"
            + " JOIN placement_steps st ON st.attempt_id = a.id AND st.skill = g.skill"
            + " LEFT JOIN placement_links l ON l.id = a.link_id";
    /** Phần Nói đang tới lượt: chưa xong và không còn phần chưa xong nào đứng trước. */
    private static final String IN_ROOM = "(g.skill = 'SPEAKING' AND st.finished_at IS NULL AND NOT EXISTS (SELECT 1 FROM placement_steps p"
            + " WHERE p.attempt_id = a.id AND p.finished_at IS NULL AND p.position < st.position))";
    /** Phần Nói đã hoãn thì ẩn tới khi tới lượt lại. */
    private static final String VISIBLE = " WHERE (g.graded_at IS NOT NULL OR st.finished_at IS NOT NULL OR " + IN_ROOM + ")";
    private static final String SELECT = "SELECT a.id, g.skill, a.full_name, a.phone, a.bank_id, l.id, l.note, st.finished_at,"
            + " g.grader_id, g.band, g.graded_at, " + IN_ROOM
            + ", g.percent, g.level" + FROM;
    /** Chưa chấm trước, trong đó đang chờ thi Nói đứng đầu (tới lượt trước đứng trước), rồi giờ nộp. */
    private static final String ORDER = " ORDER BY (g.graded_at IS NOT NULL), (NOT " + IN_ROOM + "), CASE WHEN " + IN_ROOM
            + " THEN st.started_at ELSE st.finished_at END, a.id, g.skill DESC";

    /** Bộ lọc, null = bỏ qua. status: WAITING, CLAIMED, GRADED. */
    public record Filter(Long sessionId, String skill, String status) {}

    private final JdbcTemplate jdbc;

    AdminPlacementGradingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> search(Filter f, int limit, int offset) {
        List<Object> args = new ArrayList<>();
        String sql = SELECT + where(f, args) + ORDER + " LIMIT ? OFFSET ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, (rs, n) -> row(rs), args.toArray());
    }

    public long count(Filter f) {
        List<Object> args = new ArrayList<>();
        Long n = jdbc.queryForObject("SELECT count(*)" + FROM + where(f, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    private static String where(Filter f, List<Object> args) {
        var sql = new StringBuilder(VISIBLE);
        if (f.sessionId() != null) {
            sql.append(" AND a.link_id = ?");
            args.add(f.sessionId());
        }
        if (f.skill() != null) {
            sql.append(" AND g.skill = ?");
            args.add(f.skill());
        }
        if (f.status() != null) {
            sql.append(switch (f.status()) {
                case "WAITING" -> " AND g.graded_at IS NULL AND g.grader_id IS NULL";
                case "CLAIMED" -> " AND g.graded_at IS NULL AND g.grader_id IS NOT NULL";
                default -> " AND g.graded_at IS NOT NULL";
            });
        }
        return sql.toString();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5), rs.getObject(6, Long.class),
                rs.getString(7), instant(rs.getObject(8, OffsetDateTime.class)), rs.getObject(9, Long.class), rs.getBigDecimal(10),
                instant(rs.getObject(11, OffsetDateTime.class)), rs.getBoolean(12),
                rs.getObject(13, Integer.class), rs.getString(14) == null ? null : CefrLevel.valueOf(rs.getString(14)));
    }

    private static Instant instant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }
}
