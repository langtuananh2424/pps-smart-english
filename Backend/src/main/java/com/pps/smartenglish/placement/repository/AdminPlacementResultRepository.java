package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.service.PlacementStage;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Truy vấn đọc cho màn Kết quả đầu vào và người dùng link (FR-ADM-06); không chọn token hay câu trả lời. */
@Repository
public class AdminPlacementResultRepository {

    /** Bộ lọc, null = bỏ qua. nameLike đã escape bằng '!'; phoneDigits chỉ gồm chữ số. */
    public record Filter(Long testId, Long sessionId, Long linkId, String status, String nameLike, String phoneDigits) {}

    public record Row(long id, String fullName, String phone, long testId, boolean guest, Instant startedAt, Instant submittedAt,
                      BigDecimal overallBand, String overallLevel, String skillResults, String status, Long sessionId,
                      Instant sessionStartsAt, Instant sessionEntryUntil, boolean hasWriting, String examCode, Long linkId, String linkNote,
                      boolean hasSpeaking) {}

    public record LinkUsed(long id, String note, long testId) {}

    private static final String FROM = " FROM placement_attempts a LEFT JOIN placement_sessions s ON s.id = a.session_id"
            + " LEFT JOIN placement_manual_grades sg ON sg.attempt_id = a.id AND sg.skill = 'SPEAKING'";
    /** Nối thêm link ở câu đọc dòng: một truy vấn cho cả trang. */
    private static final String LINK_JOIN = " LEFT JOIN placement_links l ON l.id = a.link_id";
    private static final String SELECT = "SELECT a.id, a.full_name, a.phone, a.bank_id, a.user_id IS NULL, a.started_at, a.submitted_at,"
            + " a.overall_band, a.overall_level, a.skill_results::text, " + PlacementStage.ADMIN_STATUS_SQL
            + ", a.session_id, s.starts_at, s.entry_until, a.writing_time_limit_sec IS NOT NULL, a.exam_code, a.link_id, l.note,"
            + " a.has_speaking" + FROM + LINK_JOIN + " WHERE ";

    private final JdbcTemplate jdbc;

    AdminPlacementResultRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> search(Filter f, Instant now, long beforeId, int limit, int offset) {
        List<Object> args = statusArgs(now);
        args.add(beforeId);
        String sql = SELECT + "a.id < ?" + where(f, now, args) + " ORDER BY a.id DESC LIMIT ? OFFSET ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, (rs, n) -> row(rs), args.toArray());
    }

    public long count(Filter f, Instant now) {
        List<Object> args = new ArrayList<>();
        Long n = jdbc.queryForObject("SELECT count(*)" + FROM + " WHERE 1 = 1" + where(f, now, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    public Optional<Row> find(long id, Instant now) {
        List<Object> args = statusArgs(now);
        args.add(id);
        return jdbc.query(SELECT + "a.id = ?", (rs, n) -> row(rs), args.toArray()).stream().findFirst();
    }

    public List<Long> testIds() {
        return jdbc.queryForList("SELECT DISTINCT bank_id FROM placement_attempts ORDER BY bank_id", Long.class);
    }

    /** Link đã có lượt làm, mới nhất trước. */
    public List<LinkUsed> usedLinks(int limit) {
        return jdbc.query("SELECT l.id, l.note, l.bank_id FROM placement_links l WHERE EXISTS"
                        + " (SELECT 1 FROM placement_attempts a WHERE a.link_id = l.id) ORDER BY l.id DESC LIMIT ?",
                (rs, n) -> new LinkUsed(rs.getLong(1), rs.getString(2), rs.getLong(3)), limit);
    }

    private static List<Object> statusArgs(Instant now) {
        return new ArrayList<>(Collections.nCopies(PlacementStage.ADMIN_STATUS_PARAMS, Timestamp.from(now)));
    }

    private static String where(Filter f, Instant now, List<Object> args) {
        var sql = new StringBuilder();
        if (f.testId() != null) {
            sql.append(" AND a.bank_id = ?");
            args.add(f.testId());
        }
        if (f.sessionId() != null) {
            sql.append(" AND a.session_id = ?");
            args.add(f.sessionId());
        }
        if (f.linkId() != null) {
            sql.append(" AND a.link_id = ?");
            args.add(f.linkId());
        }
        if (f.status() != null) {
            sql.append(" AND (").append(PlacementStage.ADMIN_STATUS_SQL).append(") = ?");
            args.addAll(statusArgs(now));
            args.add(f.status());
        }
        if (f.nameLike() != null) {
            sql.append(" AND LOWER(a.full_name) LIKE ? ESCAPE '!'");
            args.add(f.nameLike());
        }
        if (f.phoneDigits() != null) {
            sql.append(" AND a.phone LIKE ?");
            args.add("%" + f.phoneDigits() + "%");
        }
        return sql.toString();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4), rs.getBoolean(5),
                instant(rs.getObject(6, OffsetDateTime.class)), instant(rs.getObject(7, OffsetDateTime.class)),
                rs.getBigDecimal(8), rs.getString(9), rs.getString(10), rs.getString(11), rs.getObject(12, Long.class),
                instant(rs.getObject(13, OffsetDateTime.class)), instant(rs.getObject(14, OffsetDateTime.class)), rs.getBoolean(15),
                rs.getString(16), rs.getObject(17, Long.class), rs.getString(18), rs.getBoolean(19));
    }

    private static Instant instant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }
}
