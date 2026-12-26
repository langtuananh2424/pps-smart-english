package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.exercise.repository.ExtraPoolRepository;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Tester D-202 (MATCH): không lộ đáp án, câu trả lời sai hình dạng không gây 500, Luyện thêm nhận Cách A và loại Cách B, phân quyền CMS. */
class MatchTesterTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired
    private ExtraPoolRepository pool;

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private long bank() {
        long c = insert("courses", Map.of("slug", "mt-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED"));
    }

    private static Map<String, Object> wayA() {
        return Map.of("type", "MATCH", "prompt", "p",
                "payload", Map.of("items", List.of(Map.of("id", "i1", "text", "Rain"), Map.of("id", "i2", "text", "Wind")),
                        "options", List.of(Map.of("id", "optSecretA", "text", "so"), Map.of("id", "optSecretB", "text", "but")), "display", "LINES"),
                "answerKey", Map.of("matches", Map.of("i1", "optSecretB", "i2", "optSecretA")));
    }

    private long group(Account a, long bank) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("title", "G"));
        body.put("layout", json.readTree("{\"kind\":\"OPTIONS\",\"display\":\"GRID\",\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}"));
        return idOf(postJson(CMS + "/banks/" + bank + "/groups", a, body).andExpect(status().isCreated()), "id");
    }

    private static Map<String, Object> wayB(long group, String option) {
        return Map.of("type", "MATCH", "prompt", "p", "groupId", group, "payload", Map.of("item", "Statement"), "answerKey", Map.of("option", option));
    }

    @Test
    void studentBankAndAttemptCarryNoMatchKey() throws Exception {
        var a = admin();
        long bank = bank();
        postJson(CMS + "/banks/" + bank + "/questions", a, wayA()).andExpect(status().isCreated());
        long g = group(a, bank);
        postJson(CMS + "/banks/" + bank + "/questions", a, wayB(g, "B")).andExpect(status().isCreated());
        var u = student(0);
        String body = getJson("/api/banks/" + bank, u).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("answerKey"))))
                .andExpect(content().string(not(containsString("\"matches\""))))
                .andExpect(content().string(not(containsString("\"option\""))))
                .andReturn().getResponse().getContentAsString();
        assertTrue(body.contains("\"display\":\"GRID\""), "bố cục GRID trả về cho học viên");
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated())
                .andExpect(content().string(not(containsString("\"matches\""))));
    }

    @Test
    void malformedAndCorrectAnswersAreGradedWithoutServerError() throws Exception {
        var a = admin();
        long bank = bank();
        long qa = idOf(postJson(CMS + "/banks/" + bank + "/questions", a, wayA()).andExpect(status().isCreated()), "id");
        long qb = idOf(postJson(CMS + "/banks/" + bank + "/questions", a, wayB(group(a, bank), "B")).andExpect(status().isCreated()), "id");
        Map<String, Object> many = new HashMap<>();
        for (int i = 0; i < 2000; i++) {
            many.put("k" + i, "x");
        }
        for (Object shape : List.of("x", List.of(1), Map.of("matches", "x"), Map.of("matches", List.of("a")), Map.of("matches", many),
                Map.of("value", Map.of("a", 1)), Map.of("option", "B"), Map.of("pairs", Map.of("i1", "optSecretB")), Map.of("value", "x".repeat(20_000)))) {
            var u = student(0);
            long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
            int code = postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                    Map.of("questionId", qa, "answer", shape), Map.of("questionId", qb, "answer", shape)))).andReturn().getResponse().getStatus();
            assertTrue(code < 500, "status " + code);
            if (code == 200) {
                assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject("select coalesce(sum(credit), 0) from student_answers where attempt_id = ?",
                        BigDecimal.class, attempt)), String.valueOf(shape).substring(0, Math.min(60, String.valueOf(shape).length())));
            }
        }
        var u = student(0);
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                Map.of("questionId", qa, "answer", Map.of("matches", Map.of("i1", "optSecretB", "i2", "optSecretB"))),
                Map.of("questionId", qb, "answer", Map.of("value", "B"))))).andExpect(status().isOk());
        assertEquals(0, new BigDecimal("1.50").compareTo(jdbc.queryForObject("select sum(credit) from student_answers where attempt_id = ?", BigDecimal.class, attempt)));
    }

    @Test
    void extraPoolTakesWayAOnly() throws Exception {
        long course = insert("courses", Map.of("slug", "mtx-" + UUID.randomUUID(), "title", "K", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "status", "PUBLISHED", "mode", "PRACTICE"));
        long a = question(bank, "MATCH", 1, "a", "{\"items\":[{\"id\":\"i\",\"text\":\"x\"}],\"options\":[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"}]}",
                "{\"matches\":{\"i\":\"A\"}}");
        long g = insert("question_groups", Map.of("bank_id", bank, "title", "G"));
        for (String variant : new String[] {null, "MATCH_INFO"}) {
            long b = question(bank, "MATCH", 2, "b", "{\"item\":\"x\"}", "{\"option\":\"A\"}");
            jdbc.update("update questions set group_id = ?, variant = ? where id = ?", g, variant, b);
        }
        var u = student(0);
        var picked = new HashSet<Long>();
        pool.candidates(u.id(), course, List.of(topic), List.of("MATCH"), 50).forEach(c -> picked.add(c.questionId()));
        assertEquals(Set.of(a), picked);
    }

    @Test
    void onlyStaffWriteMatchQuestions() throws Exception {
        long bank = bank();
        postJson(CMS + "/banks/" + bank + "/questions", student(0), wayA()).andExpect(status().isForbidden());
        var t = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ASSISTANT'", t.id());
        postJson(CMS + "/banks/" + bank + "/questions", login(t.email(), PASSWORD), wayA()).andExpect(status().isForbidden());
        postJson(CMS + "/banks/" + bank + "/questions", null, wayA()).andExpect(status().isUnauthorized());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }
}
