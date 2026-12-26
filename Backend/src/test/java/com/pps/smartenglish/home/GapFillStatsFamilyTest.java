package com.pps.smartenglish.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** D-193: thống kê theo dạng tách GAP_FILL theo họ của biến thể (null: CHOICE_FILL, DICTATION/FORM: LISTENING, còn lại: IELTS). */
class GapFillStatsFamilyTest extends AiTestSupport {

    private long gap(long bank, int order, String variant) {
        long id = question(bank, "GAP_FILL", order, "q" + order, "{}", "{}");
        if (variant != null) {
            jdbc.update("update questions set variant = ? where id = ?", variant, id);
        }
        return id;
    }

    @Test
    void gapFillRowsSplitByFamilyAndMergeSameFamily() throws Exception {
        long c = insert("courses", Map.of("slug", "gf-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "P", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        long plain = gap(bank, 1, null);
        long dictation = gap(bank, 2, "DICTATION");
        long form = gap(bank, 3, "FORM");
        long shortQ = gap(bank, 4, "SHORT");
        var u = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', ?)",
                u.id(), c, OffsetDateTime.now().minusDays(1));
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at) values (?, ?, ?)", u.id(), bank, OffsetDateTime.now());
        long attempt = jdbc.queryForObject("select max(id) from student_exercise_attempts", Long.class);
        for (long q : new long[] {plain, dictation, form, shortQ}) {
            jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) values (?, ?, true)", attempt, q);
        }
        JsonNode n = json.readTree(getJson("/api/me/courses/" + c + "/exercise-stats", u).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());
        assertEquals(3, n.get("byType").size()); // DICTATION và FORM cùng họ LISTENING: một dòng
        var rows = new java.util.TreeMap<String, long[]>();
        n.get("byType").forEach(r -> rows.put(r.get("family").asText(), new long[] {r.get("questionCount").asLong(), r.get("answered").asLong()}));
        assertEquals(Map.of("CHOICE_FILL", 1L, "LISTENING", 2L, "IELTS", 1L),
                Map.of("CHOICE_FILL", rows.get("CHOICE_FILL")[0], "LISTENING", rows.get("LISTENING")[0], "IELTS", rows.get("IELTS")[0]));
        assertEquals(2L, rows.get("LISTENING")[1]);
    }

    @Test
    void weakestCarriesFamilyOfTheWeakGapFillRow() throws Exception {
        long c = insert("courses", Map.of("slug", "gw-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "P", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        long plain = gap(bank, 1, null);
        long listening = gap(bank, 2, "DICTATION");
        var u = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at) values (?, ?, 'ACTIVE', ?)",
                u.id(), c, OffsetDateTime.now().minusDays(1));
        for (int i = 0; i < 10; i++) { // CHOICE_FILL đúng hết, LISTENING sai hết
            jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at) values (?, ?, ?)", u.id(), bank, OffsetDateTime.now());
            long attempt = jdbc.queryForObject("select max(id) from student_exercise_attempts", Long.class);
            jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) values (?, ?, true)", attempt, plain);
            jdbc.update("insert into student_answers (attempt_id, question_id, is_correct) values (?, ?, false)", attempt, listening);
        }
        JsonNode n = json.readTree(getJson("/api/me/courses/" + c + "/exercise-stats", u).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());
        assertEquals("GAP_FILL", n.at("/weakest/type").asText());
        assertEquals("LISTENING", n.at("/weakest/family").asText());
    }
}
