package com.pps.smartenglish.lms.repository;

import com.pps.smartenglish.catalog.dto.VocabDtos.CardStat;
import com.pps.smartenglish.shared.persistence.SqlTimes;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

/** Phiên luyện từ và số lần đúng của từng thẻ (V112). questions, answers là JSON do VocabPracticeService đọc ghi. */
@Repository
public class VocabSessionRepository {

    public static final String OPEN = "OPEN";
    public static final String DONE = "DONE";
    public static final String EXPIRED = "EXPIRED";

    private static final String SELECT = "SELECT id, user_id, set_id, status, questions::text, answers::text, correct_words, total_words, "
            + "first_completion, created_at FROM vocab_practice_sessions ";

    public record Row(long id, long userId, long setId, String status, String questions, String answers, int correctWords, int totalWords,
                      boolean first, Instant createdAt) {}

    private final JdbcTemplate jdbc;

    VocabSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Row> find(long id, long userId) {
        return jdbc.query(SELECT + "WHERE id = ? AND user_id = ?", (rs, i) -> row(rs), id, userId).stream().findFirst();
    }

    public Optional<Row> lock(long id, long userId) {
        return jdbc.query(SELECT + "WHERE id = ? AND user_id = ? FOR UPDATE", (rs, i) -> row(rs), id, userId).stream().findFirst();
    }

    public Optional<Row> findOpen(long userId, long setId) {
        return jdbc.query(SELECT + "WHERE user_id = ? AND set_id = ? AND status = 'OPEN'", (rs, i) -> row(rs), userId, setId)
                .stream().findFirst();
    }

    public boolean hasOpen(long userId, long setId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM vocab_practice_sessions WHERE user_id = ? AND set_id = ? AND status = 'OPEN')",
                Boolean.class, userId, setId));
    }

    /** Đã có phiên mở (kể cả do request chạy song song) thì không tạo thêm; gọi findOpen để lấy phiên đang mở. */
    public void insertIfNoOpen(long userId, long setId, String questions, Instant now) {
        jdbc.update("""
                INSERT INTO vocab_practice_sessions (user_id, set_id, questions, created_at) VALUES (?, ?, ?::jsonb, ?)
                ON CONFLICT (user_id, set_id) WHERE status = 'OPEN' DO NOTHING
                """, userId, setId, questions, Timestamp.from(now));
    }

    public void save(long id, String questions, String answers) {
        jdbc.update("UPDATE vocab_practice_sessions SET questions = ?::jsonb, answers = ?::jsonb WHERE id = ?", questions, answers, id);
    }

    public void finish(long id, int correct, int total, boolean first, Instant now) {
        jdbc.update("""
                UPDATE vocab_practice_sessions
                SET status = 'DONE', correct_words = ?, total_words = ?, first_completion = ?, finished_at = ? WHERE id = ?
                """, correct, total, first, Timestamp.from(now), id);
    }

    public void expire(long id, Instant now) {
        jdbc.update("UPDATE vocab_practice_sessions SET status = 'EXPIRED', finished_at = ? WHERE id = ? AND status = 'OPEN'",
                Timestamp.from(now), id);
    }

    public int expireOpen(Instant createdBefore, Instant now, int batch) {
        return jdbc.update("""
                UPDATE vocab_practice_sessions SET status = 'EXPIRED', finished_at = ?
                WHERE status = 'OPEN' AND id IN (SELECT id FROM vocab_practice_sessions WHERE status = 'OPEN' AND created_at < ?
                    ORDER BY created_at LIMIT ? FOR UPDATE SKIP LOCKED)
                """, Timestamp.from(now), Timestamp.from(createdBefore), batch);
    }

    public int deleteClosed(Instant finishedBefore, int batch) {
        return jdbc.update("""
                DELETE FROM vocab_practice_sessions WHERE id IN (SELECT id FROM vocab_practice_sessions
                    WHERE status <> 'OPEN' AND finished_at < ? ORDER BY finished_at LIMIT ? FOR UPDATE SKIP LOCKED)
                """, Timestamp.from(finishedBefore), batch);
    }

    public Map<Long, CardStat> stats(long userId, long setId) {
        Map<Long, CardStat> out = new HashMap<>();
        jdbc.query("""
                SELECT v.card_id, v.correct_count, v.last_correct, v.last_practiced_at
                FROM vocab_card_stats v JOIN flashcards f ON f.id = v.card_id WHERE v.user_id = ? AND f.set_id = ?
                """, (RowCallbackHandler) rs -> out.put(rs.getLong(1),
                new CardStat(rs.getInt(2), rs.getBoolean(3), SqlTimes.instant(rs.getObject(4)))), userId, setId);
        return out;
    }

    /** Đúng thì +1, sai thì -1 (không dưới 0). Thẻ đã bị xóa giữa phiên thì bỏ qua. */
    public void recordCards(long userId, Map<Long, Boolean> results, Instant now) {
        List<Object[]> rows = results.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new Object[] {userId, e.getValue() ? 1 : 0, e.getValue(), Timestamp.from(now), e.getKey(), e.getValue() ? 1 : -1}).toList();
        jdbc.batchUpdate("""
                INSERT INTO vocab_card_stats (user_id, card_id, correct_count, last_correct, last_practiced_at)
                SELECT ?, f.id, ?, ?, ? FROM flashcards f WHERE f.id = ?
                ON CONFLICT (user_id, card_id) DO UPDATE SET correct_count = greatest(0, vocab_card_stats.correct_count + ?),
                    last_correct = excluded.last_correct, last_practiced_at = excluded.last_practiced_at
                """, rows);
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(rs.getLong("id"), rs.getLong("user_id"), rs.getLong("set_id"), rs.getString("status"), rs.getString("questions"),
                rs.getString("answers"), rs.getInt("correct_words"), rs.getInt("total_words"), rs.getBoolean("first_completion"),
                SqlTimes.instant(rs.getObject("created_at")));
    }
}
