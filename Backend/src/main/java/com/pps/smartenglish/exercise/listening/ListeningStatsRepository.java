package com.pps.smartenglish.exercise.listening;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Đếm theo học viên cho Luyện ép (mục 7.3-7.4): số lượt đã nộp và số lần sai của từng câu. JdbcTemplate như LearningStatsRepository
 * để H2 và PostgreSQL cho cùng kết quả. Chỉ tính các lượt COUNT_ONLY của học viên trên bộ, có id không vượt lượt đang xem,
 * nên kết quả của một lượt luôn như nhau dù xem lại sau này.
 */
@Repository
public class ListeningStatsRepository {

    /** partId: Phần hiệu lực của câu, null nếu câu không thuộc nhóm nào (D-210: đếm lượt riêng từng part). */
    public record WrongCount(long questionId, long wrongCount, Long partId) {}

    private final JdbcTemplate jdbc;

    ListeningStatsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Số lượt đã nộp tới và gồm lượt upToAttemptId. assignmentId khác null (D-143): chỉ đếm lượt của bài giao đó; null: mọi lượt
     * Luyện ép của học viên trên bộ.
     */
    public int submittedCount(long userId, long bankId, Long assignmentId, long upToAttemptId) {
        return jdbc.queryForObject("select count(*) from student_exercise_attempts where user_id = ? and bank_id = ? "
                + "and result_mode = 'COUNT_ONLY' and submitted_at is not null and id <= ?" + (assignmentId == null ? "" : " and assignment_id = ?"),
                Integer.class, args(userId, bankId, upToAttemptId, assignmentId));
    }

    private static Object[] args(Object... base) {
        return java.util.Arrays.stream(base).filter(java.util.Objects::nonNull).toArray();
    }

    /**
     * Câu sai từ threshold lần trở lên, nhiều lần sai trước. Chỉ tính dòng cùng phiên bản đáp án hiện tại của câu:
     * đáp án đã sửa thì lần sai cũ không tính oan (mục 7.3).
     */
    public List<WrongCount> hardQuestions(long userId, long bankId, Long assignmentId, long upToAttemptId, int threshold) {
        return jdbc.query("select a.question_id, count(*), coalesce(g.part_id, g.id) from student_answers a "
                + "join student_exercise_attempts t on t.id = a.attempt_id join questions q on q.id = a.question_id "
                + "left join question_groups g on g.id = q.group_id "
                + "where t.user_id = ? and t.bank_id = ? and t.result_mode = 'COUNT_ONLY' and t.submitted_at is not null and t.id <= ? "
                + "and a.is_correct = false and a.answer_version = q.answer_version and q.archived_at is null "
                + (assignmentId == null ? "" : "and t.assignment_id = ? ")
                + "group by a.question_id, coalesce(g.part_id, g.id) having count(*) >= ? order by 2 desc, 1",
                (rs, i) -> new WrongCount(rs.getLong(1), rs.getLong(2), (Long) rs.getObject(3)), args(userId, bankId, upToAttemptId, assignmentId, threshold));
    }

    /** D-222: số câu còn hiệu lực của từng part (khóa null = câu không thuộc nhóm), theo id part tăng dần. */
    java.util.Map<Long, Integer> liveParts(long bankId) {
        var out = new java.util.TreeMap<Long, Integer>(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        jdbc.query("select coalesce(g.part_id, g.id), count(*) from questions q left join question_groups g on g.id = q.group_id "
                + "where q.bank_id = ? and q.archived_at is null group by coalesce(g.part_id, g.id)",
                rs -> { out.put((Long) rs.getObject(1), rs.getInt(2)); }, bankId);
        return out;
    }

    /** D-210: các lượt Luyện ép đã nộp của học viên trên bộ, id tăng dần, id <= upToAttemptId. assignmentId null = chỉ lượt tự học (khớp phạm vi markBankCompleted). */
    List<ForcedPass.Attempt> attemptsOf(long userId, long bankId, Long assignmentId, long upToAttemptId) {
        return attempts("t.user_id = ? and t.bank_id = ? and t.result_mode = 'COUNT_ONLY' and t.id <= ?" + (assignmentId == null ? " and t.assignment_id is null" : " and t.assignment_id = ?"),
                args(userId, bankId, upToAttemptId, assignmentId));
    }

    /** D-210: mọi lượt đã nộp của bài giao (mọi người nhận), id tăng dần. */
    List<ForcedPass.Attempt> attemptsOfAssignment(long assignmentId) {
        return attempts("t.assignment_id = ?", assignmentId);
    }

    /** Một dòng mỗi (lượt, part); part theo coalesce(part_id, id) của nhóm (D-182), null nếu câu không thuộc nhóm. */
    private List<ForcedPass.Attempt> attempts(String where, Object... args) {
        record Row(long attempt, long user, boolean retry, Long part, int correct, int total) {}
        var rows = jdbc.query("select t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id), "
                + "sum(case when a.is_correct = true then 1 else 0 end), count(*) "
                + "from student_exercise_attempts t join student_answers a on a.attempt_id = t.id join questions q on q.id = a.question_id "
                + "left join question_groups g on g.id = q.group_id where t.submitted_at is not null and " + where
                + " group by t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id) order by t.id",
                (rs, i) -> new Row(rs.getLong(1), rs.getLong(2), rs.getBoolean(3), (Long) rs.getObject(4), rs.getInt(5), rs.getInt(6)), args);
        var byAttempt = new java.util.LinkedHashMap<Long, ForcedPass.Attempt>();
        for (Row r : rows) {
            byAttempt.computeIfAbsent(r.attempt(), id -> new ForcedPass.Attempt(id, r.user(), r.retry(), new java.util.HashMap<>()))
                    .parts().put(r.part(), new ForcedPass.Part(r.correct(), r.total()));
        }
        return List.copyOf(byAttempt.values());
    }

    /** Ghi một lần mỗi (lượt, câu); xem lại không tạo dòng mới. Trả true nếu là lần đầu. */
    public boolean recordScriptView(long userId, long questionId, long attemptId, Instant now) {
        return jdbc.update("insert into script_views (user_id, question_id, attempt_id, viewed_at) "
                + "select ?, ?, ?, ? where not exists (select 1 from script_views where attempt_id = ? and question_id = ?)",
                userId, questionId, attemptId, OffsetDateTime.ofInstant(now, ZoneOffset.UTC), attemptId, questionId) > 0;
    }
}
