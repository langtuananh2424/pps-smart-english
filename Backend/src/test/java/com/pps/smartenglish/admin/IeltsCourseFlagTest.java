package com.pps.smartenglish.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** D-161: cờ courses.is_ielts quyết định bộ nào được soạn biến thể câu riêng của IELTS; CMS bộ trả ielts và skill. */
class IeltsCourseFlagTest extends ApiTestBase {

    private static final String CMS = "/api/admin/cms";

    private static MockHttpServletRequestBuilder post(String url) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), "Password123!");
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    private long idOf(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private record Place(long course, long topic) {}

    private Place place(boolean ielts) {
        long c = insert("courses", Map.of("slug", "i-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "is_ielts", ielts));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        return new Place(c, insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED", "skill", "READING")));
    }

    private long bank(Account a, long topic) throws Exception {
        return idOf(call(post(CMS + "/topics/" + topic + "/banks"), a, Map.of("title", "Bộ", "isTrial", false)).andExpect(status().isCreated()));
    }

    private static Map<String, Object> gapPayload() {
        return Map.of("gaps", java.util.List.of(Map.of("id", "1", "mode", "TYPE")));
    }

    private static Map<String, Object> gapKey() {
        return Map.of("gaps", Map.of("1", Map.of("accepted", java.util.List.of("1996"))));
    }

    private static Map<String, Object> shortAnswer() {
        return Map.of("type", "GAP_FILL", "variant", "SHORT", "prompt", "When was it built?", "payload", gapPayload(), "answerKey", gapKey());
    }

    @Test
    void ieltsQuestionTypeRejectedInPlainCourseAcceptedInIeltsCourse() throws Exception {
        var a = admin();
        long plain = bank(a, place(false).topic());
        call(post(CMS + "/banks/" + plain + "/questions"), a, shortAnswer()).andExpect(status().isBadRequest());
        long ielts = bank(a, place(true).topic());
        call(post(CMS + "/banks/" + ielts + "/questions"), a, shortAnswer()).andExpect(status().isCreated());
    }

    @Test
    void existingIeltsQuestionStaysEditableInPlainBankButTypeCannotBeSwitchedTo() throws Exception {
        var a = admin();
        var p = place(false);
        long bank = bank(a, p.topic());
        long q = idOf(call(post(CMS + "/banks/" + bank + "/questions"), a, Map.of("type", "CHOICE_ONE", "prompt", "p", "choices", java.util.List.of(
                Map.of("label", "A", "content", "Therefore", "isCorrect", false), Map.of("label", "B", "content", "However", "isCorrect", true)))));
        call(patch(CMS + "/questions/" + q), a, Map.of("type", "GAP_FILL", "variant", "SHORT", "payload", gapPayload(), "answerKey", gapKey()))
                .andExpect(status().isBadRequest());
        call(patch(CMS + "/questions/" + q), a, Map.of("explanation", "ok")).andExpect(status().isOk());
    }

    @Test
    void ieltsOnlyVariantCannotBeSetByPatchInPlainBankButIeltsBankCan() throws Exception {
        var a = admin();
        long plain = bank(a, place(false).topic());
        long q = idOf(call(post(CMS + "/banks/" + plain + "/questions"), a, Map.of("type", "GAP_FILL", "prompt", "p", "payload", gapPayload(),
                "answerKey", gapKey())).andExpect(status().isCreated()));
        call(patch(CMS + "/questions/" + q), a, Map.of("variant", "SHORT")).andExpect(status().isBadRequest());
        long ielts = bank(a, place(true).topic());
        long q2 = idOf(call(post(CMS + "/banks/" + ielts + "/questions"), a, Map.of("type", "GAP_FILL", "prompt", "p", "payload", gapPayload(),
                "answerKey", gapKey())).andExpect(status().isCreated()));
        call(patch(CMS + "/questions/" + q2), a, Map.of("variant", "SHORT")).andExpect(status().isOk());
    }

    private static Map<String, Object> matchSingle(String variant) {
        var body = new java.util.HashMap<String, Object>(Map.of("type", "MATCH", "prompt", "p", "payload", Map.of("item", "Paragraph B"),
                "answerKey", Map.of("option", "ii")));
        body.put("variant", variant);
        return body;
    }

    @Test
    void matchVariantsAreIeltsOnlyButPlainMatchIsNot() throws Exception {
        var a = admin();
        long plain = bank(a, place(false).topic());
        call(post(CMS + "/banks/" + plain + "/questions"), a, Map.of("type", "MATCH", "prompt", "p",
                "payload", Map.of("items", java.util.List.of(Map.of("id", "1", "text", "x")),
                        "options", java.util.List.of(Map.of("id", "A", "text", "a"), Map.of("id", "B", "text", "b"))),
                "answerKey", Map.of("matches", Map.of("1", "A")))).andExpect(status().isCreated());
        for (String v : java.util.List.of("MATCH_INFO", "MATCH_HEADINGS", "MATCH_FEATURES", "MATCH_ENDINGS", "MATCHING", "MAP")) {
            call(post(CMS + "/banks/" + plain + "/questions"), a, matchSingle(v)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details['type']").exists());
        }
        long q = idOf(call(post(CMS + "/banks/" + plain + "/questions"), a, Map.of("type", "GAP_FILL", "prompt", "p", "payload", gapPayload(),
                "answerKey", gapKey())).andExpect(status().isCreated()));
        call(patch(CMS + "/questions/" + q), a, Map.of("type", "MATCH", "variant", "MAP", "payload", Map.of("item", "x"),
                "answerKey", Map.of("option", "A"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details['type']").exists());
        // Cách B không biến thể cũng phải thuộc nhóm, nên bị từ chối ở bước kiểm nhóm chứ không phải khóa IELTS
        call(post(CMS + "/banks/" + plain + "/questions"), a, matchSingle(null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['groupId']").exists());
    }

    @Test
    void bankViewCarriesIeltsAndSkillAndFlagDefaultsFalse() throws Exception {
        var a = admin();
        var yes = place(true);
        var no = place(false);
        bank(a, yes.topic());
        bank(a, no.topic());
        call(get(CMS + "/topics/" + yes.topic() + "/banks"), a, null).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ielts").value(true)).andExpect(jsonPath("$[0].skill").value("READING"));
        call(get(CMS + "/topics/" + no.topic() + "/banks"), a, null).andExpect(jsonPath("$[0].ielts").value(false));
    }

    @Test
    void courseCanBeFlaggedThroughPatch() throws Exception {
        var a = admin();
        long c = insert("courses", Map.of("slug", "f-" + UUID.randomUUID(), "title", "Khóa", "status", "DRAFT"));
        call(patch(CMS + "/courses/" + c), a, Map.of("ielts", true)).andExpect(status().isOk()).andExpect(jsonPath("$.ielts").value(true));
    }
}
