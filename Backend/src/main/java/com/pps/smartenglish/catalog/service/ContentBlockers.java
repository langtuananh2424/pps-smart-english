package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.port.TopicBanks;
import com.pps.smartenglish.shared.error.Msg;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Dữ liệu học viên hoặc thứ ngoài nhánh đang dùng nhánh nội dung: có thì không xóa (SRS FR-ADM-02, FR-ADM-06,
 * lịch sử học viên không bao giờ mất). Mỗi dòng: khóa, mã câu dịch, truy vấn đếm theo :courses :levels :topics :lessons :banks :flashcards.
 */
@Component
class ContentBlockers {

    /** Câu hỏi của các bộ trong nhánh. */
    static final String QUESTIONS = "(select id from questions where bank_id in (:banks))";

    private static final Map<String, String[]> RULES = new LinkedHashMap<>();

    static {
        rule("enrollments", "blocker_enrollments", "select count(distinct user_id) from user_course_enrollments where course_id in (:courses)");
        rule("attempts", "blocker_attempts", "select count(*) from student_exercise_attempts where bank_id in (:banks) or course_id in (:courses)");
        rule("placementAttempts", "blocker_placement_attempts", "select count(*) from placement_attempts where bank_id in (:banks)");
        // lượt luyện thêm thuộc bộ ngoài nhánh nhưng đã lấy câu của nhánh
        rule("extraAttempts", "blocker_extra_attempts", "select count(distinct x.attempt_id) from (select attempt_id from attempt_questions where question_id in "
                + QUESTIONS + " union select attempt_id from student_answers where question_id in " + QUESTIONS + ") x"
                + " join student_exercise_attempts t on t.id = x.attempt_id where t.bank_id not in (:banks)");
        rule("writing", "blocker_writing", "select count(*) from writing_sessions where question_id in " + QUESTIONS);
        rule("speaking", "blocker_speaking", "select count(*) from speaking_submissions where question_id in " + QUESTIONS);
        // cùng định nghĩa với sửa câu/nhập lại/hoàn tác: bắt cả chấm lại, kiểm tra câu, xem script mà các dòng trên không đếm
        rule("usedQuestions", "blocker_used_questions", null); // đếm qua TopicBanks
        rule("lessonProgress", "blocker_lesson_progress", "select count(*) from lesson_progress where lesson_id in (:lessons)");
        // FR-AI-05: lịch sử luyện phát âm từ trong glossary của bài (chủ dự án chốt chặn xóa 2026-12-19)
        rule("pronunciation", "blocker_pronunciation", "select count(*) from word_pronunciation_attempts a join lesson_glossary g"
                + " on g.id = a.glossary_id where g.lesson_id in (:lessons)");
        rule("flashcardProgress", "blocker_flashcard_progress", "select count(*) from flashcard_set_progress where set_id in (:flashcards)");
        rule("aiPeriodUsage", "blocker_ai_period_usage", "select count(*) from ai_period_usage where course_id in (:courses)");
        rule("classes", "blocker_classes", "select count(*) from classes where course_id in (:courses)");
        rule("classMembers", "blocker_class_members", "select count(*) from class_members where course_id in (:courses)");
        rule("assignments", "blocker_assignments", "select count(*) from assignments where bank_id in (:banks) or question_id in " + QUESTIONS);
        // đề luyện tập khác gắn vào khóa/chủ đề của nhánh; liên kết của chính bộ bị xóa thì xóa theo (ContentTreeDeleter)
        rule("practiceSets", "blocker_practice_sets", "select count(distinct bank_id) from (select bank_id from practice_set_courses where course_id in (:courses)"
                + " union all select bank_id from practice_set_topics where topic_id in (:topics)) p where bank_id not in (:banks)");
        rule("products", "blocker_products", "select count(distinct product_id) from product_levels where level_id in (:levels)");
        rule("bonusCourses", "blocker_bonus_courses", "select count(*) from (select product_id from product_bonus_courses where course_id in (:courses)"
                + " union all select order_item_id from order_item_bonus_courses where course_id in (:courses)) b");
    }

    private final NamedParameterJdbcTemplate jdbc;

    private final TopicBanks banks;

    ContentBlockers(NamedParameterJdbcTemplate jdbc, TopicBanks banks) {
        this.jdbc = jdbc;
        this.banks = banks;
    }

    void addAuthoringBlockers(ContentBranch branch, boolean protectedBanks, Map<String, Msg> found) {
        if (protectedBanks) {
            found.put("protectedContent", Msg.of("blocker_protected_content"));
        }
        // Nhật ký bất biến giữ được lần xuất bản kể cả sau khi nội dung trở về bản nháp.
        var published = jdbc.queryForObject("""
                select exists (
                    select 1 from topics t where t.id in (:topics) and (t.status = 'PUBLISHED' or exists (
                        select 1 from audit_logs a where a.target_type = 'TOPIC' and a.target_id = cast(t.id as varchar) and a.action = 'PUBLISH'))
                    union all
                    select 1 from lessons l where l.id in (:lessons) and (l.status = 'PUBLISHED' or exists (
                        select 1 from audit_logs a where a.target_type = 'LESSON' and a.target_id = cast(l.id as varchar) and a.action = 'PUBLISH'))
                    union all
                    select 1 from question_banks b where b.id in (:banks) and (b.status = 'PUBLISHED' or exists (
                        select 1 from audit_logs a where a.target_type = 'BANK' and a.target_id = cast(b.id as varchar) and a.action = 'PUBLISH'))
                    union all
                    select 1 from flashcard_sets f where f.id in (:flashcards) and (f.status = 'PUBLISHED' or exists (
                        select 1 from audit_logs a where a.target_type = 'FLASHCARD_SET' and a.target_id = cast(f.id as varchar) and a.action = 'PUBLISH'))
                )
                """, branch.params(), Boolean.class);
        if (Boolean.TRUE.equals(published)) {
            found.put("publishedContent", Msg.of("blocker_published_content"));
        }
    }

    /** Khóa blocker -> câu chưa dịch kèm số lượng; rỗng khi xóa được. */
    @SuppressWarnings("unchecked")
    Map<String, Msg> find(ContentBranch branch) {
        var params = branch.params();
        Map<String, Msg> found = new LinkedHashMap<>();
        RULES.forEach((key, rule) -> {
            Long n = rule[1] == null ? Long.valueOf(banks.countUsedQuestions((List<Long>) params.getValue("banks")))
                    : jdbc.queryForObject(rule[1], params, Long.class);
            if (n != null && n > 0) {
                found.put(key, Msg.of(rule[0], n));
            }
        });
        return found;
    }

    private static void rule(String key, String code, String countSql) {
        RULES.put(key, new String[] {code, countSql});
    }
}
