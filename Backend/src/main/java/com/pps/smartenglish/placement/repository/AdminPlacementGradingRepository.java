package com.pps.smartenglish.placement.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Hàng chờ chấm Viết: bài đã nộp, nộp trước đứng trước. */
@Repository
public class AdminPlacementGradingRepository {

    public record Row(long attemptId, String fullName, String phone, long testId, Long sessionId, Instant sessionStartsAt,
                      Instant submittedAt, Long graderId, BigDecimal band, String comment, Instant gradedAt) {}

    private static final String FROM = " FROM placement_attempts a"
            + " JOIN placement_manual_grades g ON g.attempt_id = a.id AND g.skill = 'WRITING'"
            + " LEFT JOIN placement_sessions s ON s.id = a.session_id WHERE a.writing_submitted_at IS NOT NULL";
    private static final String SELECT = "SELECT a.id, a.full_name, a.phone, a.bank_id, a.session_id, s.starts_at,"
            + " a.writing_submitted_at, g.grader_id, g.band, g.comment, g.graded_at" + FROM;

    private final JdbcTemplate jdbc;

    AdminPlacementGradingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** status: WAITING, CLAIMED, GRADED hoặc null = tất cả. */
    public List<Row> search(Long sessionId, String status, int limit, int offset) {
        List<Object> args = new ArrayList<>();
        String sql = SELECT + where(sessionId, status, args) + " ORDER BY (g.band IS NOT NULL), a.writing_submitted_at, a.id LIMIT ? OFFSET ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, (rs, n) -> row(rs), args.toArray());
    }

    public long count(Long sessionId, String status) {
        List<Object> args = new ArrayList<>();
        Long n = jdbc.queryForObject("SELECT count(*)" + FROM + where(sessionId, status, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    public Optional<Row> find(long attemptId) {
        return jdbc.query(SELECT + " AND a.id = ?", (rs, n) -> row(rs), attemptId).stream().findFirst();
    }

    private static String where(Long sessionId, String status, List<Object> args) {
        var sql = new StringBuilder();
        if (sessionId != null) {
            sql.append(" AND a.session_id = ?");
            args.add(sessionId);
        }
        if (status != null) {
            sql.append(switch (status) {
                case "WAITING" -> " AND g.band IS NULL AND g.grader_id IS NULL";
                case "CLAIMED" -> " AND g.band IS NULL AND g.grader_id IS NOT NULL";
                default -> " AND g.band IS NOT NULL";
            });
        }
        return sql.toString();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4), rs.getObject(5, Long.class),
                instant(rs.getObject(6, OffsetDateTime.class)), instant(rs.getObject(7, OffsetDateTime.class)),
                rs.getObject(8, Long.class), rs.getBigDecimal(9), rs.getString(10), instant(rs.getObject(11, OffsetDateTime.class)));
    }

    private static Instant instant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }
}
