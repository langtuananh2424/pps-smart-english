package com.pps.smartenglish.pronunciation.repository;

import com.pps.smartenglish.pronunciation.domain.WordProgress;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** FR-AI-05: lượt luyện và tiến độ từng từ. Mọi câu lọc theo user_id nên không đọc được tiến độ người khác. */
@Repository
public class WordPronunciationRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 5;
    private static final RowMapper<WordProgress> PROGRESS = (rs, i) -> new WordProgress(rs.getInt("best_score"), rs.getInt("attempts"));

    private final JdbcTemplate jdbc;

    WordPronunciationRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
    }

    /** Trả id lượt vừa chèn (dùng làm ref_id của XP nên mỗi lượt cộng đúng một lần). */
    public long insertAttempt(long userId, long glossaryId, int score) {
        return jdbc.queryForObject(
                "insert into word_pronunciation_attempts (user_id, glossary_id, score) values (?, ?, ?) returning id",
                Long.class, userId, glossaryId, score);
    }

    /** Một câu nguyên tử: hai lượt đồng thời không mất lượt đếm hay điểm cao nhất (không đọc rồi ghi). */
    public WordProgress upsertProgress(long userId, long glossaryId, int score) {
        return jdbc.queryForObject("""
                insert into word_pronunciation_progress (user_id, glossary_id, best_score, attempts, first_practiced_at, last_practiced_at)
                values (?, ?, ?, 1, current_timestamp, current_timestamp)
                on conflict (user_id, glossary_id) do update set
                    best_score = greatest(word_pronunciation_progress.best_score, excluded.best_score),
                    attempts = word_pronunciation_progress.attempts + 1,
                    last_practiced_at = excluded.last_practiced_at
                returning best_score, attempts
                """, PROGRESS, userId, glossaryId, score);
    }

    public Optional<WordProgress> findProgress(long userId, long glossaryId) {
        return jdbc.query("select best_score, attempts from word_pronunciation_progress where user_id = ? and glossary_id = ?",
                PROGRESS, userId, glossaryId).stream().findFirst();
    }
}
