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

/** Truy vấn đọc cho màn Kết quả đầu vào (FR-ADM-06); không chọn token hay câu trả lời. */
@Repository
public class AdminPlacementResultRepository {

    /** Bộ lọc, null = bỏ qua. nameLike đã escape bằng '!'; phoneDigits chỉ gồm chữ số. */
    public record Filter(Long testId, Boolean submitted, String nameLike, String phoneDigits) {}

    public record Row(long id, String fullName, String phone, long testId, boolean guest, Instant startedAt, Instant submittedAt,
                      BigDecimal overallBand, String overallLevel, String skillResults) {}

    private static final String SELECT = "SELECT id, full_name, phone, bank_id, user_id IS NULL, started_at, submitted_at,"
            + " overall_band, overall_level, skill_results::text FROM placement_attempts WHERE ";

    private final JdbcTemplate jdbc;

    AdminPlacementResultRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> search(Filter f, long beforeId, int limit, int offset) {
        List<Object> args = new ArrayList<>(List.of(beforeId));
        String sql = SELECT + "id < ?" + where(f, args) + " ORDER BY id DESC LIMIT ? OFFSET ?";
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql, (rs, n) -> row(rs), args.toArray());
    }

    public long count(Filter f) {
        List<Object> args = new ArrayList<>();
        Long n = jdbc.queryForObject("SELECT count(*) FROM placement_attempts WHERE 1 = 1" + where(f, args), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    public Optional<Row> find(long id) {
        return jdbc.query(SELECT + "id = ?", (rs, n) -> row(rs), id).stream().findFirst();
    }

    public List<Long> testIds() {
        return jdbc.queryForList("SELECT DISTINCT bank_id FROM placement_attempts ORDER BY bank_id", Long.class);
    }

    private static String where(Filter f, List<Object> args) {
        var sql = new StringBuilder();
        if (f.testId() != null) {
            sql.append(" AND bank_id = ?");
            args.add(f.testId());
        }
        if (f.submitted() != null) {
            sql.append(f.submitted() ? " AND submitted_at IS NOT NULL" : " AND submitted_at IS NULL");
        }
        if (f.nameLike() != null) {
            sql.append(" AND LOWER(full_name) LIKE ? ESCAPE '!'");
            args.add(f.nameLike());
        }
        if (f.phoneDigits() != null) {
            sql.append(" AND phone LIKE ?");
            args.add("%" + f.phoneDigits() + "%");
        }
        return sql.toString();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4), rs.getBoolean(5),
                instant(rs.getObject(6, OffsetDateTime.class)), instant(rs.getObject(7, OffsetDateTime.class)),
                rs.getBigDecimal(8), rs.getString(9), rs.getString(10));
    }

    private static Instant instant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }
}
