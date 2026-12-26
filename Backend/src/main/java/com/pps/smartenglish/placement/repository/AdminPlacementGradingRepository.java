package com.pps.smartenglish.placement.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Hàng chờ chấm: mỗi dòng là một kỹ năng của một lượt đã nộp Viết (16.4). */
@Repository
public class AdminPlacementGradingRepository {

    public record Row(long attemptId, String skill, String fullName, String phone, long testId, Long sessionId,
                      Instant sessionStartsAt, Instant submittedAt, Long graderId, BigDecimal band, String comment, Instant gradedAt) {}

    private static final String FROM = " FROM placement_attempts a"
            + " JOIN placement_manual_grades g ON g.attempt_id = a.id"
            + " LEFT JOIN placement_sessions s ON s.id = CASE WHEN g.skill = 'WRITING'"
            + " THEN COALESCE(a.writing_session_id, a.session_id) ELSE a.session_id END WHERE a.writing_submitted_at IS NOT NULL";
    private static final String SELECT = "SELECT a.id, g.skill, a.full_name, a.phone, a.bank_id, s.id, s.starts_at,"
            + " a.writing_submitted_at, g.grader_id, g.band, g.comment, g.graded_at" + FROM;
    private static final String ABSENT = "(g.skill = 'SPEAKING' AND g.band IS NULL AND a.speaking_absent_at IS NOT NULL)";
    /** Thi lại Nói chỉ vào hàng chờ từ giờ mở ca mới; một tham số là giờ hiện tại. */
    private static final String QUEUED = "(g.skill <> 'SPEAKING' OR NOT a.speaking_retake OR g.band IS NOT NULL OR"
            + " a.speaking_invited_at IS NOT NULL OR (s.starts_at <= ? AND s.status <> 'CANCELLED'))";
    private static final String ORDER = " ORDER BY (g.band IS NOT NULL), CASE WHEN g.skill = 'SPEAKING' AND a.speaking_retake"
            + " THEN s.starts_at ELSE a.writing_submitted_at END, a.id, g.skill DESC";

    /** Bộ lọc, null = bỏ qua. status: WAITING, CLAIMED, GRADED, ABSENT; dòng đã vắng chỉ hiện khi lọc ABSENT. */
    public record Filter(Long sessionId, String skill, String status) {}

    private final JdbcTemplate jdbc;

    AdminPlacementGradingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> search(Filter f, Instant now, int limit, int offset) {
        List<Object> args = new ArrayList<>();
        String sql = SELECT + where(f, now, args) + ORDER + " LIMIT ? OFFSET ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, (rs, n) -> row(rs), args.toArray());
    }

    public long count(Filter f, Instant now) {
        List<Object> args = new ArrayList<>();
        Long n = jdbc.queryForObject("SELECT count(*)" + FROM + where(f, now, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    /** Dòng Viết của một lượt, làm phần đầu của trang chấm. */
    public Optional<Row> find(long attemptId) {
        return jdbc.query(SELECT + " AND g.skill = 'WRITING' AND a.id = ?", (rs, n) -> row(rs), attemptId).stream().findFirst();
    }

    private static String where(Filter f, Instant now, List<Object> args) {
        var sql = new StringBuilder();
        if (f.sessionId() != null) {
            sql.append(" AND s.id = ?");
            args.add(f.sessionId());
        }
        if (f.skill() != null) {
            sql.append(" AND g.skill = ?");
            args.add(f.skill());
        }
        if ("ABSENT".equals(f.status())) {
            return sql.append(" AND ").append(ABSENT).toString();
        }
        sql.append(" AND NOT ").append(ABSENT).append(" AND ").append(QUEUED);
        args.add(Timestamp.from(now));
        if (f.status() != null) {
            sql.append(switch (f.status()) {
                case "WAITING" -> " AND g.band IS NULL AND g.grader_id IS NULL";
                case "CLAIMED" -> " AND g.band IS NULL AND g.grader_id IS NOT NULL";
                default -> " AND g.band IS NOT NULL";
            });
        }
        return sql.toString();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5), rs.getObject(6, Long.class),
                instant(rs.getObject(7, OffsetDateTime.class)), instant(rs.getObject(8, OffsetDateTime.class)),
                rs.getObject(9, Long.class), rs.getBigDecimal(10), rs.getString(11), instant(rs.getObject(12, OffsetDateTime.class)));
    }

    private static Instant instant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }
}
