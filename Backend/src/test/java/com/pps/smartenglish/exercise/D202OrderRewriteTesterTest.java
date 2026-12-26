package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tester PR 5 D-202: ORDER, PICK_IN_TEXT, FIX_ERROR, REWRITE qua API thật (CMS tạo câu, học viên đọc đề và nộp).
 * Các ca đánh dấu "LỖI" fail trên code hiện tại; sửa xong phải pass.
 */
class D202OrderRewriteTesterTest extends AiTestSupport {

    private Account admin() throws Exception {
        var a = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", a.id());
        return login(a.email(), PASSWORD);
    }

    private org.springframework.test.web.servlet.ResultActions create(Account admin, long bank, String type, Object payload, Object key) throws Exception {
        var body = new HashMap<String, Object>(Map.of("type", type, "prompt", "Câu " + type, "payload", payload));
        if (key != null) {
            body.put("answerKey", key);
        }
        return postJson("/api/admin/cms/banks/" + bank + "/questions", admin, body);
    }

    private long created(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return json.readTree(r.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode shownQuestion(long bank, Account u, long qid) throws Exception {
        var res = getJson("/api/banks/" + bank, u).andExpect(status().isOk());
        for (JsonNode q : json.readTree(res.andReturn().getResponse().getContentAsString()).get("questions")) {
            if (q.get("id").asLong() == qid) {
                return q;
            }
        }
        throw new AssertionError("không thấy câu " + qid);
    }

    private static List<Map<String, String>> units(String prefix, List<String> texts) {
        var out = new ArrayList<Map<String, String>>();
        for (int i = 0; i < texts.size(); i++) {
            out.add(Map.of("id", prefix + (i + 1), "text", texts.get(i)));
        }
        return out;
    }

    private static String joinedText(JsonNode units, String sep) {
        var parts = new ArrayList<String>();
        units.forEach(u -> parts.add(u.get("text").asText()));
        return String.join(sep, parts);
    }

    /**
     * LỖI (cao): ORDER xếp từ giữ id khối do CMS/import sinh tuần tự theo thứ tự đúng (u1..uN, CMS WordsEditor nextId và
     * ChoiceTemplates.Order "u"+(i+1); dữ liệu GRAMMAR_BUILD cũ b1..bN). Xáo payload không đủ: sắp khối theo id là ra câu đúng.
     */
    @Test
    void wordOrderIdsDoNotRevealTheCorrectOrder() throws Exception {
        var admin = admin();
        long bank = bank(true);
        var words = List.of("She", "has", "lived", "here", "since", "2010");
        // id ngẫu nhiên nên một câu có 1/720 khả năng tình cờ trùng thứ tự; ba câu cùng trùng thì mới là id lộ đáp án
        var questions = new ArrayList<Long>();
        for (int i = 0; i < 3; i++) {
            questions.add(created(create(admin, bank, "ORDER", Map.of("units", units("u", words), "join", "SPACE"),
                    Map.of("accepted", List.of(String.join(" ", words))))));
        }
        var u = student(0);
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated());
        int revealed = 0;
        for (long qid : questions) {
            var shown = new ArrayList<JsonNode>();
            shownQuestion(bank, u, qid).get("payload").get("units").forEach(shown::add);
            shown.sort(Comparator.comparing(n -> n.get("id").asText()));
            revealed += words.equals(shown.stream().map(n -> n.get("text").asText()).toList()) ? 1 : 0;
        }
        assertNotEquals(questions.size(), revealed, "sắp khối theo id ra đúng thứ tự đáp án: id lộ đáp án");
    }

    /**
     * LỖI (trung bình): câu ORDER 2 khối lưu sẵn thứ tự đã xáo (import, nút Xáo của CMS, LETTER_ORDER cũ) luôn hiện đúng thứ tự đáp án:
     * BankService.shuffled xoay 1 bước khi trùng thứ tự LƯU, mà thứ tự lưu lúc này là thứ tự sai duy nhất.
     */
    @Test
    void twoLetterOrderStoredScrambledIsNotShownSolved() throws Exception {
        var admin = admin();
        long bank = bank(true);
        // người soạn bấm Xáo: lưu "i","h"; đáp án "hi"
        long qid = created(create(admin, bank, "ORDER", Map.of("units", List.of(Map.of("id", "a", "text", "i"), Map.of("id", "b", "text", "h")), "join", "NONE"),
                Map.of("accepted", List.of("hi"))));
        int solved = 0;
        for (int i = 0; i < 4; i++) {
            var u = student(0);
            postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated());
            if (joinedText(shownQuestion(bank, u, qid).get("payload").get("units"), "").equalsIgnoreCase("hi")) {
                solved++;
            }
        }
        assertEquals(0, solved, "lượt nào cũng thấy sẵn từ đúng");
    }

    /**
     * LỖI (trung bình): validator so tập từ sau khi bỏ dấu câu, grader so TextMatch giữ dấu câu giữa câu. Câu dưới đây qua validator
     * nhưng không thứ tự nào chấm đúng (khối "Hello," luôn giữ dấu phẩy). Mong đợi: 400.
     */
    @Test
    void orderKeyThatNoArrangementCanMatchIsRejected() throws Exception {
        var admin = admin();
        long bank = bank(true);
        var res = create(admin, bank, "ORDER", Map.of("units", units("u", List.of("Hello,", "world")), "join", "SPACE"),
                Map.of("accepted", List.of("Hello world")));
        int code = res.andReturn().getResponse().getStatus();
        if (code == 201) {
            long qid = json.readTree(res.andReturn().getResponse().getContentAsString()).get("id").asLong();
            // chứng minh câu không làm đúng được
            var u = student(0);
            long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
            // thứ tự "Hello, world" (đúng nghĩa nhất) vẫn bị chấm sai
            var hello = new ArrayList<JsonNode>();
            shownQuestion(bank, u, qid).get("payload").get("units").forEach(hello::add);
            hello.sort(Comparator.comparing(n -> n.get("text").asText().startsWith("Hello") ? 0 : 1));
            postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", qid,
                    "answer", Map.of("order", hello.stream().map(n -> n.get("id").asText()).toList())))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.results[0].isCorrect").value(false));
        }
        assertEquals(400, code, "câu không có thứ tự nào chấm đúng mà vẫn lưu được");
    }

    /** Câu trả lời ORDER sai hình dạng: luôn 200 và sai, không 500. */
    @Test
    void malformedOrderAnswersAreWrongNotServerErrors() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long qid = created(create(admin, bank, "ORDER", Map.of("units", units("u", List.of("very", "very", "good")), "join", "SPACE"),
                Map.of("accepted", List.of("very very good"))));
        List<Object> shapes = new ArrayList<>(List.of(Map.of("order", "u1u2u3"), Map.of("order", List.of(Map.of("x", 1), List.of(1), true)),
                Map.of("order", List.of("u1", "u2", "u9")), Map.of("order", List.of("u1", "u1", "u3")), Map.of("order", List.of("u1", "u2")),
                Map.of("order", List.of("u1", "u2", "u3", "u3")), List.of("u1", "u2", "u3"), "u1 u2 u3", 42, Map.of()));
        var nullOrder = new HashMap<String, Object>();
        nullOrder.put("order", null);
        shapes.add(nullOrder);
        for (Object shape : shapes) {
            var u = student(0);
            long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
            int code = postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", qid, "answer", shape))))
                    .andReturn().getResponse().getStatus();
            assertTrue(code == 200 || code == 400, "hình dạng " + shape + " trả " + code);
            if (code == 200) {
                getJson("/api/attempts/" + attempt, u).andExpect(jsonPath("$.results[0].isCorrect").value(false));
            }
        }
        // hai khối trùng chữ đổi chỗ vẫn đúng
        var u = student(0);
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        // id do server sinh (không còn u1..u3): lấy từ đề học viên; hai khối "very" đổi chỗ
        var ids = new ArrayList<String>();
        shownQuestion(bank, u, qid).get("payload").get("units").forEach(n -> ids.add(n.get("id").asText()));
        var texts = new ArrayList<String>();
        shownQuestion(bank, u, qid).get("payload").get("units").forEach(n -> texts.add(n.get("text").asText()));
        var veryIds = new ArrayList<String>();
        for (int i = 0; i < ids.size(); i++) {
            (texts.get(i).equals("very") ? veryIds : new ArrayList<String>()).add(ids.get(i));
        }
        String good = ids.get(texts.indexOf("good"));
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", qid, "answer", Map.of("order", List.of(veryIds.get(1), veryIds.get(0), good))))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results[0].isCorrect").value(true));
    }

    /** DTO học viên (đọc đề) của 4 kiểu không mang đáp án. */
    @Test
    void learnerPayloadCarriesNoAnswerForTheFourTypes() throws Exception {
        var admin = admin();
        long bank = bank(true);
        created(create(admin, bank, "ORDER", Map.of("units", units("u", List.of("Zebra", "quokka")), "join", "SPACE"), Map.of("accepted", List.of("Zebra quokka"))));
        created(create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", List.of("It", "was", "built"), "select", "WORD", "scoring", "ALL"),
                Map.of("spans", List.of(Map.of("start", 2, "end", 2, "element", "PASSIVE")))));
        created(create(admin, bank, "FIX_ERROR", Map.of("tokens", List.of("He", "go")), Map.of("position", 1, "corrections", List.of("xylophonist"))));
        created(create(admin, bank, "REWRITE", Map.of("sentence", "They built it.", "requiredElement", "PASSIVE"), Map.of("accepted", List.of("Marmalade sentence."))));
        var u = student(0);
        postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated());
        String body = getJson("/api/banks/" + bank, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String leak : List.of("accepted", "\"spans\"", "corrections", "answerKey", "Zebra quokka", "xylophonist", "Marmalade", "\"element\"")) {
            assertFalse(body.contains(leak), "đề học viên lộ " + leak);
        }
    }

    /** CMS: luật bắt buộc của REWRITE, PICK_IN_TEXT. */
    @Test
    void cmsRejectsInvalidRewriteAndPickDrafts() throws Exception {
        var admin = admin();
        long bank = bank(true);
        create(admin, bank, "REWRITE", Map.of("sentence", "s"), null).andExpect(status().isBadRequest());
        create(admin, bank, "REWRITE", Map.of("sentence", "s", "requiredWord", "although"), Map.of("acceptedAnswers", List.of("x"))).andExpect(status().isBadRequest());
        create(admin, bank, "REWRITE", Map.of("sentence", "s", "requiredWord", "  "), null).andExpect(status().isBadRequest());
        created(create(admin, bank, "REWRITE", Map.of("sentence", "s", "requiredWord", "although"), Map.of()));
        var tokens = List.of("It", "was", "built", "yesterday");
        create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", tokens, "select", "WORD"), Map.of("spans", List.of(Map.of("start", 1, "end", 2, "element", "PASSIVE"))))
                .andExpect(status().isBadRequest());
        create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", tokens), Map.of("spans", List.of(Map.of("start", 1, "end", 2)))).andExpect(status().isBadRequest());
        create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", tokens), Map.of("spans", List.of(Map.of("start", 3, "end", 4, "element", "PASSIVE")))).andExpect(status().isBadRequest());
        create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", tokens, "select", "word"), Map.of("spans", List.of(Map.of("start", 1, "end", 1, "element", "PASSIVE"))))
                .andExpect(status().isBadRequest());
        create(admin, bank, "PICK_IN_TEXT", Map.of("tokens", tokens, "scoring", "SOME"), Map.of("spans", List.of(Map.of("start", 1, "end", 1, "element", "PASSIVE"))))
                .andExpect(status().isBadRequest());
        // học viên không gọi được API CMS
        var u = student(0);
        create(u, bank, "REWRITE", Map.of("sentence", "s", "requiredWord", "although"), null).andExpect(status().isForbidden());
    }

    /**
     * LỖI (trung bình, cần Opus chốt): REWRITE có cả requiredWord và requiredElement (D-202 cho phép) thì input job REWRITE_GRADE chỉ mang
     * requiredWord; Cam không biết yếu tố ngữ pháp bắt buộc (RewriteJobInput.build dùng asText(default)).
     */
    @Test
    void rewriteWithWordAndElementSendsBothRequirementsToCam() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long qid = created(create(admin, bank, "REWRITE", Map.of("sentence", "They built the bridge. It was cold.", "requiredWord", "although",
                "requiredElement", "PASSIVE"), null));
        var u = student(2);
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", qid,
                "answer", Map.of("text", "Although it was cold, the bridge was built."))))).andExpect(status().isOk());
        String input = jdbc.queryForObject("select input::text from ai_jobs where attempt_id = ? and kind = 'REWRITE_GRADE'", String.class, attempt);
        assertTrue(input.contains("although"), input);
        assertTrue(input.contains("PASSIVE"), "input job thiếu requiredElement: " + input);
    }
}
