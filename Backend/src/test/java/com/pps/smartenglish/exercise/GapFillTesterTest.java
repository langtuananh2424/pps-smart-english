package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.exercise.repository.ExtraPoolRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Tester D-202 (GAP_FILL): đáp án không lộ trước khi nộp, câu trả lời sai hình dạng không gây 500, khóa IELTS theo biến thể (D-161),
 * Luyện thêm loại SENTENCE/SHORT và Cách B, phân quyền CMS.
 */
class GapFillTesterTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired
    private ExtraPoolRepository pool;

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    /** Bộ luyện tập trong khóa thường hoặc khóa IELTS (D-161). */
    private long bankIn(boolean ielts) {
        long c = insert("courses", Map.of("slug", "gf-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "is_ielts", ielts));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED"));
    }

    private ResultActions create(Account a, long bank, Map<String, Object> body) throws Exception {
        return postJson(CMS + "/banks/" + bank + "/questions", a, body);
    }

    private long group(Account a, long bank, String layout) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("title", "G"));
        body.put("layout", json.readTree(layout));
        return idOf(postJson(CMS + "/banks/" + bank + "/groups", a, body).andExpect(status().isCreated()), "id");
    }

    private static Map<String, Object> oneGap(String variant) {
        var m = new HashMap<String, Object>(Map.of("type", "GAP_FILL", "prompt", "p",
                "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x"))))));
        if (variant != null) {
            m.put("variant", variant);
        }
        return m;
    }

    private static Map<String, Object> slotted(String variant, long group, String slot) {
        var m = new HashMap<String, Object>(Map.of("type", "GAP_FILL", "prompt", "p", "groupId", group,
                "payload", Map.of("slot", slot, "mode", "TYPE"), "answerKey", Map.of("accepted", List.of("x"))));
        if (variant != null) {
            m.put("variant", variant);
        }
        return m;
    }

    // ---------- không lộ đáp án ----------

    @Test
    void studentPayloadOfMixedGapsCarriesNoAnswer() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bankIn(false);
        long q = idOf(create(admin, bank, Map.of("type", "GAP_FILL", "prompt", "p",
                "payload", Map.of("text", "I {1} it, {2} and {3}.", "gaps", List.of(
                        Map.of("id", "1", "mode", "TYPE"),
                        Map.of("id", "2", "mode", "SELECT", "options", List.of(Map.of("id", "a", "text", "alpha"), Map.of("id", "b", "text", "beta"))),
                        Map.of("id", "3", "mode", "BANK")),
                        "bank", Map.of("words", List.of(Map.of("id", "w1", "text", "cat"), Map.of("id", "w2", "text", "dog")))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("secretword")), "2", Map.of("option", "b"),
                        "3", Map.of("option", "w2"))))).andExpect(status().isCreated()), "id");

        var u = student(0);
        String body = getJson("/api/banks/" + bank, u).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("secretword"))))
                .andExpect(content().string(not(containsString("answerKey"))))
                .andExpect(content().string(not(containsString("\"option\""))))
                .andExpect(content().string(not(containsString("isCorrect"))))
                .andReturn().getResponse().getContentAsString();
        JsonNode payload = json.readTree(body).at("/questions/0/payload");
        assertEquals(q, json.readTree(body).at("/questions/0/id").asLong());
        for (JsonNode o : payload.at("/gaps/1/options")) {
            assertEquals(Set.of("id", "text"), fieldNames(o), "lựa chọn chỉ có id và chữ");
        }
        for (JsonNode w : payload.at("/bank/words")) {
            assertEquals(Set.of("id", "text"), fieldNames(w));
        }
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated())
                .andExpect(content().string(not(containsString("secretword")))), "id");
        assertTrue(attempt > 0);
    }

    private static Set<String> fieldNames(JsonNode n) {
        Set<String> out = new HashSet<>();
        n.fieldNames().forEachRemaining(out::add);
        return out;
    }

    // ---------- câu trả lời sai hình dạng ----------

    @Test
    void malformedAnswersScoreZeroWithoutServerError() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bankIn(false);
        long a = idOf(create(admin, bank, Map.of("type", "GAP_FILL", "prompt", "p",
                "payload", Map.of("text", "{1} {2}", "gaps", List.of(Map.of("id", "1", "mode", "TYPE"),
                        Map.of("id", "2", "mode", "BANK")), "bank", Map.of("words", List.of(Map.of("id", "w1", "text", "cat")))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x")), "2", Map.of("option", "w1"))))).andExpect(status().isCreated()), "id");
        long g = group(admin, bank, "{\"kind\":\"TEXT\",\"html\":\"<p>{s1}</p>\"}");
        long b = idOf(create(admin, bank, slotted(null, g, "s1")).andExpect(status().isCreated()), "id");

        Map<String, Object> many = new LinkedHashMap<>();
        for (int i = 0; i < 2000; i++) {
            many.put("k" + i, "x");
        }
        List<Object> shapes = new ArrayList<>(List.of("x", List.of(1, 2), Map.of("gaps", "x"), Map.of("gaps", List.of("x")),
                Map.of("gaps", Map.of("1", Map.of("nested", 1), "2", List.of("w1"))), Map.of("value", Map.of("a", 1)),
                Map.of("gaps", many), Map.of("value", "x".repeat(20_000)), Map.of("gaps", Map.of("1", "x".repeat(20_000)))));
        for (Object shape : shapes) {
            var u = student(0);
            long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
            int code = postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                    Map.of("questionId", a, "answer", shape), Map.of("questionId", b, "answer", shape))))
                    .andReturn().getResponse().getStatus();
            assertTrue(code < 500, "status " + code + " for " + String.valueOf(shape).substring(0, Math.min(80, String.valueOf(shape).length())));
            if (code == 200) {
                assertEquals(0, BigDecimal.ZERO.compareTo(jdbc.queryForObject(
                        "select coalesce(sum(credit), 0) from student_answers where attempt_id = ?", BigDecimal.class, attempt)));
            }
        }
    }

    // ---------- khóa IELTS theo biến thể (D-161) ----------

    @Test
    void ieltsOnlyVariantsAreLockedToIeltsBanksButFormAndDictationAreNot() throws Exception {
        var admin = withRole("ADMIN");
        long plain = bankIn(false);
        long ielts = bankIn(true);
        for (String v : List.of("SENTENCE", "SHORT")) {
            create(admin, plain, oneGap(v)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.type").exists());
            create(admin, ielts, oneGap(v)).andExpect(status().isCreated());
        }
        long textPlain = group(admin, plain, "{\"kind\":\"TEXT\",\"html\":\"<p>{s1} {s2}</p>\"}");
        long textIelts = group(admin, ielts, "{\"kind\":\"TEXT\",\"html\":\"<p>{s1}</p>\"}");
        create(admin, plain, slotted("SUMMARY", textPlain, "s1")).andExpect(status().isBadRequest());
        create(admin, ielts, slotted("SUMMARY", textIelts, "s1")).andExpect(status().isCreated());
        create(admin, plain, slotted(null, textPlain, "s2")).andExpect(status().isCreated()); // Cách B thường không bị khóa
        long diagramFree = group(admin, plain, "{\"kind\":\"NOTE\",\"lines\":[{\"html\":\"<p>{n1}</p>\"}]}");
        create(admin, plain, slotted("NOTE", diagramFree, "n1")).andExpect(status().isBadRequest());
        long formPlain = group(admin, plain, "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"f1\"}]}");
        create(admin, plain, slotted("FORM", formPlain, "f1")).andExpect(status().isCreated()); // FORM dùng chung

        // PATCH đổi biến thể sang IELTS-only trong bộ thường bị chặn, kể cả SENTENCE
        long q = idOf(create(admin, plain, Map.of("type", "GAP_FILL", "prompt", "p",
                "payload", Map.of("text", "Built in {1}.", "gaps", List.of(Map.of("id", "1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("1990")))))).andExpect(status().isCreated()), "id");
        send(patch(CMS + "/questions/" + q).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("variant", "SENTENCE"))),
                admin.accessToken()).andExpect(status().isBadRequest());
        assertEquals(null, jdbc.queryForObject("select variant from questions where id = ?", String.class, q));
    }

    @Test
    void studentAndTeacherCannotWriteGapFillQuestions() throws Exception {
        long bank = bankIn(false);
        for (String role : List.of("ASSISTANT")) {
            create(withRole(role), bank, oneGap(null)).andExpect(status().isForbidden());
        }
        create(student(0), bank, oneGap(null)).andExpect(status().isForbidden());
        postJson(CMS + "/banks/" + bank + "/questions", null, oneGap(null)).andExpect(status().isUnauthorized());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    // ---------- Luyện thêm ----------

    @Test
    void extraPoolSkipsSentenceShortAndSlottedGaps() throws Exception {
        long course = insert("courses", Map.of("slug", "gfx-" + UUID.randomUUID(), "title", "K", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "B", "status", "PUBLISHED", "mode", "PRACTICE"));
        String p = "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}";
        String k = "{\"gaps\":{\"1\":{\"accepted\":[\"x\"]}}}";
        long plain = question(bank, "GAP_FILL", 1, "a", p, k);
        long sentence = question(bank, "GAP_FILL", 2, "b", "{\"text\":\"x {1}\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}", k);
        long shortQ = question(bank, "GAP_FILL", 3, "c", p, k);
        jdbc.update("update questions set variant = 'SENTENCE' where id = ?", sentence);
        jdbc.update("update questions set variant = 'SHORT' where id = ?", shortQ);
        long g = insert("question_groups", Map.of("bank_id", bank, "title", "G"));
        long slot = question(bank, "GAP_FILL", 4, "d", "{\"slot\":\"s1\",\"mode\":\"TYPE\"}", "{\"accepted\":[\"x\"]}");
        jdbc.update("update questions set group_id = ? where id = ?", g, slot);
        var u = student(0);

        var picked = new HashSet<Long>();
        pool.candidates(u.id(), course, List.of(topic), List.of("GAP_FILL"), 50).forEach(c -> picked.add(c.questionId()));
        assertEquals(Set.of(plain), picked);
        assertEquals(1, pool.counts(u.id(), course, List.of("GAP_FILL")).stream().mapToInt(ExtraPoolRepository.CountRow::n).sum());
    }
}
