package com.pps.smartenglish.exercise.repository;

/**
 * Một định nghĩa "câu đã có học viên dùng" cho mọi nơi (sửa câu CMS, nhập lại, hoàn tác, xóa nhánh): có dòng ở bất kỳ bảng dữ liệu
 * học viên nào có khóa ngoại tới questions (bulk-import-spec mục 4). Thêm bảng như vậy thì thêm vào đây.
 */
public final class QuestionUsage {

    /** Điều kiện SQL trên bí danh {@code q} của bảng questions. */
    public static final String USED = """
            (exists (select 1 from student_answers a where a.question_id = q.id)
                or exists (select 1 from writing_sessions w where w.question_id = q.id)
                or exists (select 1 from speaking_submissions s where s.question_id = q.id)
                or exists (select 1 from assignments x where x.question_id = q.id)
                or exists (select 1 from regrade_runs r where r.question_id = q.id)
                or exists (select 1 from attempt_question_checks c where c.question_id = q.id)
                or exists (select 1 from attempt_questions aq where aq.question_id = q.id)
                or exists (select 1 from script_views v where v.question_id = q.id)
                or exists (select 1 from reflex_clip_answers ra where ra.question_id = q.id)
                or exists (select 1 from reflex_clip_rehearsals rr where rr.question_id = q.id))
            """;

    private QuestionUsage() {}
}
