package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.repository.QuestionUsage;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Chốt chặn: mọi bảng có khóa ngoại tới questions phải là bảng nội dung của câu hoặc nằm trong QuestionUsage.USED. Migration thêm bảng
 * dữ liệu học viên mới trỏ tới câu mà quên cập nhật thì test này đỏ, tránh hoàn tác/xóa nhánh xóa mất câu đang có lịch sử.
 */
class QuestionUsageCoverageTest extends ApiTestBase {

    /** Bảng con của câu (nội dung), không phải dữ liệu học viên. */
    private static final Set<String> CONTENT = Set.of("question_choices", "question_grammar_tags", "question_hints", "question_media");

    @Test
    void everyTableReferencingQuestionsIsContentOrCountedAsUsage() {
        List<String> referencing = jdbc.queryForList("""
                select distinct cl.relname from pg_constraint c join pg_class cl on cl.oid = c.conrelid
                where c.contype = 'f' and c.confrelid = 'questions'::regclass and cl.relname <> 'questions'
                """, String.class);
        Set<String> usage = new TreeSet<>();
        for (String table : referencing) {
            if (!CONTENT.contains(table)) {
                usage.add(table);
                assertTrue(QuestionUsage.USED.contains("from " + table + " "), () -> table + " có khóa ngoại tới questions nhưng chưa có trong QuestionUsage.USED");
            }
        }
        assertEquals(Set.of("student_answers", "writing_sessions", "speaking_submissions", "assignments", "regrade_runs",
                "attempt_question_checks", "attempt_questions", "script_views", "reflex_clip_answers", "reflex_clip_rehearsals"), usage);
    }
}
