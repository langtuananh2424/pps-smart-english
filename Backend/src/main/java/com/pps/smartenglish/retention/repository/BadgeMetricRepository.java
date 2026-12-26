package com.pps.smartenglish.retention.repository;

import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * HV-GAME-07: các chỉ số xét huy hiệu, tính thẳng từ dữ liệu học đã có (không thêm bảng đếm riêng nên không lệch số).
 * Mọi truy vấn lọc theo user_id và đi theo chỉ mục có cột user_id đứng đầu.
 */
@Repository
public class BadgeMetricRepository {

    private static final int QUERY_TIMEOUT_SECONDS = 5;

    private final JdbcTemplate jdbc;

    BadgeMetricRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
    }

    public long streakBest(long userId) {
        return count("select coalesce(max(streak_best), 0) from user_profiles where user_id = ?", userId);
    }

    public long lessonsCompleted(long userId) {
        return count("select count(*) from lesson_progress where user_id = ? and completed_at is not null", userId);
    }

    /**
     * Topic DONE theo lộ trình: có bài đang phát hành và mọi bài đó đã xem xong; topic, level, khóa đều phát hành.
     * Chỉ xét topic có ít nhất một bài học viên đã xem xong, nên không quét cả danh mục.
     */
    public long topicsCompleted(long userId) {
        return count("""
                select count(*) from topics t
                join course_levels lv on lv.id = t.level_id and lv.status = 'PUBLISHED'
                join courses c on c.id = lv.course_id and c.status = 'PUBLISHED'
                where t.status = 'PUBLISHED'
                  and t.id in (select l.topic_id from lessons l join lesson_progress p on p.lesson_id = l.id
                               where p.user_id = ? and p.completed_at is not null and l.status = 'PUBLISHED')
                  and not exists (select 1 from lessons l where l.topic_id = t.id and l.status = 'PUBLISHED'
                                  and not exists (select 1 from lesson_progress p where p.lesson_id = l.id
                                                  and p.user_id = ? and p.completed_at is not null))
                """, userId, userId);
    }

    /** Bộ bài tập đã nộp lần đầu: đúng số dòng XP "EXERCISE" (mỗi bộ cộng một lần, Luyện thêm theo lượt). */
    public long exercisesSubmitted(long userId) {
        return count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE'", userId);
    }

    /** Bộ có lượt đã nộp đạt trọn điểm. Lượt Nghe ép không có điểm (D-142) nên bỏ qua. */
    public long perfectBanks(long userId) {
        return count("""
                select count(distinct bank_id) from student_exercise_attempts
                where user_id = ? and submitted_at is not null and result_mode = 'FULL'
                  and max_score > 0 and score is not null and score >= max_score
                """, userId);
    }

    private long count(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0 : v;
    }
}
