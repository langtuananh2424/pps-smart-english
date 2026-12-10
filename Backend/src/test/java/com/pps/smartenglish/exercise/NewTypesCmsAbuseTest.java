package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tester #67: payload kiểu mới độc hại hoặc quá lớn gửi qua CMS; phân quyền CMS cho kiểu mới. */
class NewTypesCmsAbuseTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private static Map<String, Object> fill(Object accepted) {
        return gap(null, accepted);
    }

    private static Map<String, Object> gap(Integer maxWords, Object accepted) {
        var g = new java.util.HashMap<String, Object>(Map.of("id", "1", "mode", "TYPE"));
        if (maxWords != null) {
            g.put("maxWords", maxWords);
        }
        return Map.of("type", "GAP_FILL", "prompt", "p", "payload", Map.of("gaps", List.of(g)),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", accepted))));
    }

    private static Map<String, Object> bankGap(Object text, Object words, Object reuse, Map<String, String> options) {
        var bank = new java.util.HashMap<String, Object>(Map.of("words", words));
        if (reuse != null) {
            bank.put("reuse", reuse);
        }
        var gaps = new java.util.ArrayList<Map<String, Object>>();
        var key = new java.util.LinkedHashMap<String, Object>();
        options.forEach((id, o) -> {
            gaps.add(Map.of("id", id, "mode", "BANK"));
            key.put(id, Map.of("option", o));
        });
        return Map.of("type", "GAP_FILL", "prompt", "p", "payload", Map.of("text", text, "gaps", gaps, "bank", bank), "answerKey", Map.of("gaps", key));
    }

    private static List<Map<String, String>> words(String... texts) {
        var out = new ArrayList<Map<String, String>>();
        for (int i = 0; i < texts.length; i++) {
            out.add(Map.of("id", "w" + (i + 1), "text", texts[i]));
        }
        return out;
    }

    @Test
    void nonEditorsCannotCreateNewTypes() throws Exception {
        long bank = bank(true);
        postJson(CMS + "/banks/" + bank + "/questions", student(0), fill(List.of("x"))).andExpect(status().isForbidden());
        postJson(CMS + "/banks/" + bank + "/questions", withRole("TEACHER"), fill(List.of("x"))).andExpect(status().isForbidden());
    }

    @Test
    void unknownFieldsAndWrongShapesAre400Not500() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(true);
        for (Map<String, Object> bad : List.<Map<String, Object>>of(
                gap(0, List.of("x")),
                gap(1, List.of("two words")),
                Map.of("type", "GAP_FILL", "prompt", "p", "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE", "maxWords", "2"))),
                        "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x"))))),
                Map.of("type", "GAP_FILL", "prompt", "p", "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE"))),
                        "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x"), "regex", ".*")))),
                fill("x"),
                Map.of("type", "TRUE_FALSE", "prompt", "p", "variant", "TF", "payload", Map.of("options", List.of("FALSE", "TRUE")), "answerKey", Map.of("value", "TRUE")),
                Map.of("type", "TRUE_FALSE", "prompt", "p", "variant", "TF", "answerKey", Map.of("value", "NOT_GIVEN")),
                Map.of("type", "CHOICE_MANY", "prompt", "p", "payload", Map.of("scoring", "SOME"),
                        "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", true), Map.of("label", "B", "content", "b", "isCorrect", false))),
                Map.of("type", "CHOICE_MANY", "prompt", "p", "answerKey", Map.of("choiceIds", List.of(1)),
                        "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", true), Map.of("label", "B", "content", "b", "isCorrect", false))),
                bankGap("{1} {1}", words("a", "A"), false, Map.of("1", "w1")),
                bankGap("{1} {2}", words("a", "b"), "yes", Map.of("1", "w1", "2", "w1")),
                bankGap("{1} {2}", words("a", "b"), false, Map.of("1", "w1", "2", "w1")),
                Map.of("type", "MATCH_OPTIONS", "prompt", "p", "payload", Map.of("items", List.of(Map.of("id", "i", "text", "t")),
                        "options", List.of(Map.of("id", "A", "text", "a"), Map.of("id", "B", "text", "b"))),
                        "answerKey", Map.of("matches", Map.of("i", "Z"))),
                Map.of("type", "MATCH_OPTIONS", "prompt", "p", "payload", Map.of("items", List.of(Map.of("id", "i", "text", "t", "html", "<b>")),
                        "options", List.of(Map.of("id", "A", "text", "a"), Map.of("id", "B", "text", "b"))),
                        "answerKey", Map.of("matches", Map.of("i", "A"))))) {
            postJson(CMS + "/banks/" + bank + "/questions", admin, bad).andExpect(status().isBadRequest())
                    .andExpect(content().string(not(containsString("Exception"))));
        }
    }

    /**
     * Prompt có giới hạn 5000 ký tự, lựa chọn 500 ký tự (CmsQuestionService), nhưng chữ trong payload kiểu mới
     * (accepted, words, items/options text) không có giới hạn nào. Payload này gửi nguyên cho mọi học viên mở bộ câu.
     */
    @Test
    void oversizedNewTypePayloadIsRejected() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(true);
        String huge = "a".repeat(200_000);
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "MATCH_OPTIONS", "prompt", "p",
                "payload", Map.of("items", List.of(Map.of("id", "i", "text", huge)),
                        "options", List.of(Map.of("id", "A", "text", "a"), Map.of("id", "B", "text", "b"))),
                "answerKey", Map.of("matches", Map.of("i", "A")))).andExpect(status().isBadRequest());

        var many = new ArrayList<Map<String, String>>();
        for (int i = 0; i < 20_000; i++) {
            many.add(Map.of("id", "w" + i, "text", "w" + i));
        }
        postJson(CMS + "/banks/" + bank + "/questions", admin, bankGap("{1}", many, false, Map.of("1", "w1"))).andExpect(status().isBadRequest());
    }
}
