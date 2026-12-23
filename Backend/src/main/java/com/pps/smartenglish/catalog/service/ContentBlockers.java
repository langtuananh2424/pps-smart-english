package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.port.TopicBanks;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Dữ liệu học viên hoặc thứ ngoài nhánh đang dùng nhánh nội dung: có thì không xóa (SRS FR-ADM-02, FR-ADM-06,
 * lịch sử học viên không bao giờ mất). Mỗi dòng: khóa, nhãn tiếng Việt, truy vấn đếm theo :courses :levels :topics :lessons :banks.
 */
@Component
class ContentBlockers {

    /** Câu hỏi của các bộ trong nhánh. */
    static final String QUESTIONS = "(select id from questions where bank_id in (:banks))";

    private static final Map<String, String[]> RULES = new LinkedHashMap<>();

    static {
        rule("enrollments", "học viên đăng ký", "select count(distinct user_id) from user_course_enrollments where course_id in (:courses)");
        rule("attempts", "lượt làm bài", "select count(*) from student_exercise_attempts where bank_id in (:banks) or course_id in (:courses)");
        rule("placementAttempts", "lượt làm bài đầu vào", "select count(*) from placement_attempts where bank_id in (:banks)");
        // lượt luyện thêm thuộc bộ ngoài nhánh nhưng đã lấy câu của nhánh
        rule("extraAttempts", "lượt luyện thêm", "select count(distinct x.attempt_id) from (select attempt_id from attempt_questions where question_id in "
                + QUESTIONS + " union select attempt_id from student_answers where question_id in " + QUESTIONS + ") x"
                + " join student_exercise_attempts t on t.id = x.attempt_id where t.bank_id not in (:banks)");
        rule("writing", "bài viết đã nộp", "select count(*) from writing_sessions where question_id in " + QUESTIONS);
        rule("speaking", "bài nói đã nộp", "select count(*) from speaking_submissions where question_id in " + QUESTIONS);
        // cùng định nghĩa với sửa câu/nhập lại/hoàn tác: bắt cả chấm lại, kiểm tra câu, xem script mà các dòng trên không đếm
        rule("usedQuestions", "câu hỏi đã có học viên dùng", null); // đếm qua TopicBanks
        rule("lessonProgress", "lượt học bài giảng", "select count(*) from lesson_progress where lesson_id in (:lessons)");
        // FR-AI-05: lịch sử luyện phát âm từ trong glossary của bài (chủ dự án chốt chặn xóa 2026-12-19)
        rule("pronunciation", "lượt luyện phát âm từ", "select count(*) from word_pronunciation_attempts a join lesson_glossary g"
                + " on g.id = a.glossary_id where g.lesson_id in (:lessons)");
        rule("aiPeriodUsage", "kỳ đã ghi lượt chấm", "select count(*) from ai_period_usage where course_id in (:courses)");
        rule("classes", "lớp", "select count(*) from classes where course_id in (:courses)");
        rule("classMembers", "thành viên lớp", "select count(*) from class_members where course_id in (:courses)");
        rule("assignments", "bài giao", "select count(*) from assignments where bank_id in (:banks) or question_id in " + QUESTIONS);
        // đề luyện tập khác gắn vào khóa/chủ đề của nhánh; liên kết của chính bộ bị xóa thì xóa theo (ContentTreeDeleter)
        rule("practiceSets", "đề luyện tập đang gắn", "select count(distinct bank_id) from (select bank_id from practice_set_courses where course_id in (:courses)"
                + " union all select bank_id from practice_set_topics where topic_id in (:topics)) p where bank_id not in (:banks)");
        rule("products", "gói bán", "select count(distinct product_id) from product_levels where level_id in (:levels)");
    }

    private final NamedParameterJdbcTemplate jdbc;

    private final TopicBanks banks;

    ContentBlockers(NamedParameterJdbcTemplate jdbc, TopicBanks banks) {
        this.jdbc = jdbc;
        this.banks = banks;
    }

    /** Khóa blocker -> "3 học viên đăng ký"; rỗng khi xóa được. */
    @SuppressWarnings("unchecked")
    Map<String, String> find(ContentBranch branch) {
        var params = branch.params();
        Map<String, String> found = new LinkedHashMap<>();
        RULES.forEach((key, rule) -> {
            Long n = rule[1] == null ? Long.valueOf(banks.countUsedQuestions((List<Long>) params.getValue("banks")))
                    : jdbc.queryForObject(rule[1], params, Long.class);
            if (n != null && n > 0) {
                found.put(key, n + " " + rule[0]);
            }
        });
        return found;
    }

    private static void rule(String key, String label, String countSql) {
        RULES.put(key, new String[] {label, countSql});
    }
}
