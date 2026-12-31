package com.pps.smartenglish.classroom;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.classroom.repository.ClassReportRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tester #303: EXPLAIN ANALYZE các truy vấn gộp mới với 20 lớp x 30 học viên x 30 bài (18.000 lượt của bài giao, 60.000 lượt tự học). Không được quét
 * tuần tự bảng lượt làm bài: bảng này lớn mãi theo toàn hệ thống, không theo số lớp của giáo viên. Các bảng còn lại ở cỡ mẫu này quá nhỏ,
 * planner quét cả bảng là đúng, nên chỉ in kế hoạch.
 * Chạy trong một transaction rồi hủy để không để lại dữ liệu cho test khác.
 */
class ClassProgressPlanTesterTest extends AiTestSupport {

    private static final int CLASSES = 20;
    private static final int SELF_STUDY = 100; // mỗi học viên

    private final List<String> scanned = new ArrayList<>(); // gom hết rồi mới khẳng định, để một truy vấn hỏng không che các truy vấn sau

    private static String sql(Class<?> repo, String method) {
        return Arrays.stream(repo.getMethods()).filter(m -> m.getName().equals(method)).findFirst().orElseThrow().getAnnotation(Query.class).value();
    }

    private String ids(String sql) {
        return jdbc.queryForList(sql, Long.class).stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private void explain(String name, String sql, String... big) {
        String plan = String.join("\n", jdbc.queryForList("explain (analyze, buffers) " + sql, String.class));
        System.out.println("[tester-plan] " + name + "\n" + plan);
        for (String table : big) {
            if (plan.contains("Seq Scan on " + table)) {
                scanned.add(name + ": " + table);
            }
        }
    }

    @Test
    @Transactional
    void batchedQueriesUseIndexes() throws Exception {
        long bank = bank(true);
        long course = jdbc.queryForObject("select lv.course_id from question_banks b join topics t on t.id = b.topic_id join course_levels lv on lv.id = t.level_id where b.id = ?", Long.class, bank);
        long q = question(bank, "CHOICE_ONE", 1, "Câu", "{}", "{}");
        long owner = student(0).id();
        jdbc.execute("set local session_replication_role = replica"); // dữ liệu mẫu tự dựng nhất quán: bỏ kiểm khóa ngoại cho nhanh
        String tag = "plan" + System.nanoTime() + "-";
        jdbc.update("insert into users (email, username) select ? || g, ? || g from generate_series(1, ?) g", tag, tag, CLASSES * 30);
        jdbc.update("insert into classes (course_id, name, starts_on, ends_on, mode, capacity) select ?, ? || g, current_date, current_date + 30, 'ONLINE', 50 from generate_series(1, ?) g", course, tag, CLASSES);
        jdbc.execute("create temp table pc on commit drop as select id, row_number() over (order by id) - 1 n from classes where name like '" + tag + "%'");
        jdbc.execute("create temp table pu on commit drop as select id, (row_number() over (order by id) - 1) / 30 n from users where username like '" + tag + "%'");
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) select c.id, ?, u.id, 'ACTIVE', ? || ':' || u.id, now() from pc c join pu u on u.n = c.n", course, course);
        jdbc.update("insert into assignments (class_id, bank_id, due_at, status, created_by) select c.id, ?, now(), 'ACTIVE', ? from pc c, generate_series(1, 30)", bank, owner);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, assignment_id, submitted_at, score, max_score) select m.user_id, a.bank_id, a.id, now(), 1, 1 from assignments a join pc c on c.id = a.class_id join class_members m on m.class_id = c.id");
        jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) select id, ?, true from student_exercise_attempts where bank_id = ?", q, bank);
        // lượt tự học không gắn bài giao: bảng thật phần lớn là loại này, và bảng nhỏ thì planner chọn quét cả bảng vì rẻ hơn
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at, score, max_score) select u.id, ?, now(), 1, 1 from pu u, generate_series(1, ?)", bank, SELF_STUDY);
        jdbc.update("insert into class_sessions (class_id, kind, mode, starts_at, ends_at, taught_by, created_by) select c.id, 'GROUP', 'ONLINE', now() - g * interval '1 day', now() + interval '1 day', ?, ? from pc c, generate_series(1, 20) g", owner, owner);
        jdbc.update("insert into attendance_marks (session_id, user_id, status, marked_by, marked_at) select s.id, m.user_id, 'PRESENT', ?, now() from class_sessions s join pc c on c.id = s.class_id join class_members m on m.class_id = c.id", owner);
        for (String t : new String[] {"users", "classes", "class_members", "assignments", "student_exercise_attempts", "student_answers", "class_sessions", "attendance_marks"}) {
            jdbc.execute("analyze " + t);
        }
        String oneAsg = ids("select id from assignments where class_id = (select id from pc where n = 5)");
        String fiveClasses = ids("select id from pc where n < 5");
        String fiveUsers = ids("select id from pu where n < 5");
        String fiveAsg = ids("select a.id from assignments a join pc c on c.id = a.class_id where c.n < 5");

        String progress = sql(AssignmentRepository.class, "progress");
        explain("progress 1 lớp, 30 bài", progress.replace(":ids", oneAsg), "student_exercise_attempts");
        explain("progress 5 lớp, 150 bài", progress.replace(":ids", fiveAsg), "student_exercise_attempts");
        explain("latestPerClass 5 lớp", sql(AssignmentRepository.class, "latestPerClass").replace(":classIds", fiveClasses).replace(":max", "50"));
        explain("attendance 5 lớp", sql(ClassReportRepository.class, "attendance").replace(":classIds", fiveClasses).replace(":ids", fiveUsers));
        // chép từ ListeningStatsRepository.rows (SQL ghép chuỗi, không lấy qua annotation được)
        explain("attemptsOfAssignments 1 lớp, 6 bài", "select t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id), "
                + "sum(case when a.is_correct = true then 1 else 0 end), count(*), t.assignment_id "
                + "from student_exercise_attempts t join student_answers a on a.attempt_id = t.id join questions q on q.id = a.question_id "
                + "left join question_groups g on g.id = q.group_id where t.submitted_at is not null and t.assignment_id in ("
                + String.join(",", Arrays.asList(oneAsg.split(",")).subList(0, 6)) + ") group by t.id, t.user_id, t.part_retry, coalesce(g.part_id, g.id), t.assignment_id order by t.id",
                "student_exercise_attempts");
        assertEquals(List.of(), scanned, "truy vấn quét tuần tự bảng lớn (kế hoạch in ở [tester-plan])");
    }
}
