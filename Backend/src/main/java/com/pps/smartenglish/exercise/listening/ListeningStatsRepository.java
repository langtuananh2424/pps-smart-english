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

    /** D-224: số câu còn hiệu lực của từng part (khóa null = câu không thuộc nhóm), theo id part tăng dần. */
    java.util.Map<Long, Integer> liveParts(long bankId) {
        return liveParts(java.util.List.of(bankId)).getOrDefault(bankId, java.util.Map.of());
    }

    /** Như liveParts cho nhiều bộ, theo id bộ. */
    java.util.Map<Long, java.util.Map<Long, Integer>> liveParts(java.util.Collection<Long> bankIds) {
        var out = new java.util.HashMap<Long, java.util.Map<Long, Integer>>();
        jdbc.query("select q.bank_id, coalesce(g.part_id, g.id), count(*) from questions q left join question_groups g on g.id = q.group_id "
                + "where q.bank_id in (" + marks(bankIds) + ") and q.archived_at is null group by q.bank_id, coalesce(g.part_id, g.id)",
                rs -> {
                    out.computeIfAbsent(rs.getLong(1), k -> new java.util.TreeMap<>(java.util.Comparator.nullsFirst(java.util.Comparator.<Long>naturalOrder())))
                            .put((Long) rs.getObject(2), rs.getInt(3));
                }, bankIds.toArray());
        return out;
    }

    private static String marks(java.util.Collection<?> values) {
        return String.join(",", java.util.Collections.nCopies(values.size(), "?"));
    }

    /** D-210: các lượt Luyện ép đã nộp của học viên trên bộ, id tăng dần, id <= upToAttemptId. assignmentId null = chỉ lượt tự học (khớp phạm vi markBankCompleted). */
    List<ForcedPass.Attempt> attemptsOf(long userId, long bankId, Long assignmentId, long upToAttemptId) {
        return build(rows("t.user_id = ? and t.bank_id = ? and t.result_mode = 'COUNT_ONLY' and t.id <= ?" + (assignmentId == null ? " and t.assignment_id is null" : " and t.assignment_id = ?"),
                args(userId, bankId, upToAttemptId, assignmentId)));
    }

    /** D-210: mọi lượt đã nộp của các bài giao (mọi người nhận), theo id bài giao, id lượt tăng dần. */
    java.util.Map<Long, List<ForcedPass.Attempt>> attemptsOfAssignments(java.util.Collection<Long> assignmentIds) {
        var out = new java.util.HashMap<Long, List<ForcedPass.Attempt>>();
        rows("t.assignment_id in (" + marks(assignmentIds) + ")", assignmentIds.toArray()).stream()
                .collect(java.util.stream.Collectors.groupingBy(Row::assignment))
                .forEach((id, list) -> out.put(id, build(list)));
        return out;
    }

    private record Row(long attempt, long user, boolean retry, Long part, int correct, int total, Long assignment) {}

    /** Một dòng mỗi (lượt, part); part theo coalesce(part_id, id) của nhóm (D-182), null nếu câu không thuộc nhóm. */
    private List<Row> rows(String where, Object... args) {
        return jdbc.query("select t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id), "
                + "sum(case when a.is_correct = true then 1 else 0 end), count(*), t.assignment_id "
                + "from student_exercise_attempts t join student_answers a on a.attempt_id = t.id join questions q on q.id = a.question_id "
                + "left join question_groups g on g.id = q.group_id where t.submitted_at is not null and " + where
                + " group by t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id), t.assignment_id order by t.id",
                (rs, i) -> new Row(rs.getLong(1), rs.getLong(2), rs.getBoolean(3), (Long) rs.getObject(4), rs.getInt(5), rs.getInt(6),
                        (Long) rs.getObject(7)), args);
    }

    private static List<ForcedPass.Attempt> build(List<Row> rows) {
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
