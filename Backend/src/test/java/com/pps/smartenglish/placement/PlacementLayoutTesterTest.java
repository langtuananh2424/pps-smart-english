package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester D-261: điểm ghép, bảo mật và hồi quy của đề đầu vào có bố cục. */
class PlacementLayoutTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String PL = "/api/placement/attempts";

    private Account admin;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("update placement_config set max_retakes = null");
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        admin = user();
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", admin.id());
        admin = login(admin.email(), PASSWORD);
        var rules = new ArrayList<Map<String, Object>>();
        for (String s : List.of("LISTENING", "READING", "GRAMMAR")) {
            rules.add(Map.of("skill", s, "minPercent", 0, "band", 3.0));
        }
        call(put(CMS + "/placement/band-rules"), admin, Map.of("rules", rules)).andExpect(status().isOk());
    }

    private Account user() throws Exception {
        var u = register(newEmail(), PASSWORD);
        return login(u.email(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return a == null ? mvc.perform(req) : send(req, a.accessToken());
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private long create(String url, Object body) throws Exception {
        return body(call(MockMvcRequestBuilders.post(url), admin, body).andExpect(status().isCreated())).get("id").asLong();
    }

    private long bank(int seconds) throws Exception {
        return create(CMS + "/placement/banks", Map.of("title", "Đầu vào", "timeLimitSec", seconds));
    }

    private long group(long bank, String title, String layout, Long partId) throws Exception {
        var body = new HashMap<String, Object>(Map.of("title", title));
        if (layout != null) {
            body.put("layout", json.readTree(layout));
        }
        if (partId != null) {
            body.put("partId", partId);
        }
        return create(CMS + "/banks/" + bank + "/groups", body);
    }

    private long slot(long bank, long group, String variant, String slot, String skill, String accepted) throws Exception {
        return create(CMS + "/banks/" + bank + "/questions", Map.of("type", "GAP_FILL", "variant", variant, "prompt", "p",
                "skill", skill, "groupId", group, "payload", Map.of("slot", slot, "mode", "TYPE"),
                "answerKey", Map.of("accepted", List.of(accepted))));
    }

    private long choice(long bank, Long group, String skill, Map<String, Object> extra) throws Exception {
        var body = new HashMap<String, Object>(Map.of("type", "CHOICE_ONE", "prompt", "Đề", "skill", skill,
                "choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                        Map.of("label", "B", "content", "Đúng", "isCorrect", true, "explanation", "BÍ MẬT"))));
        if (group != null) {
            body.put("groupId", group);
        }
        body.putAll(extra);
        return create(CMS + "/banks/" + bank + "/questions", body);
    }

    private ResultActions publish(long bank) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), admin, null);
    }

    private static final String CARD = "{\"kind\":\"CARD\",\"style\":\"AD\",\"title\":\"Sale\",\"html\":\"<p>Table</p>\"}";

    private JsonNode start(long bank, Account a) throws Exception {
        return body(call(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()), a, PlacementStartBody.of(bank)).andExpect(status().isCreated()));
    }

    private ResultActions newGroup(long bank, Object layout) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, Map.of("title", "G", "layout", layout));
    }

    /** Part cha có bài đọc và script, con CARD và TABLE; nhóm rỗng; câu đã lưu trữ nằm trong bảng; câu không nhóm. */
    @Test
    void mixedStructureStartsWithConsistentIdsAndNoSecrets() throws Exception {
        long bank = bank(1800);
        long part = create(CMS + "/banks/" + bank + "/groups", Map.of("title", "Part", "passageHtml", "<p>Bài đọc</p>", "transcriptHtml", "<p>LỜI KÍN</p>"));
        long card = group(bank, "Text 1", CARD, part);
        long table = group(bank, "Bảng", "{\"kind\":\"TABLE\",\"header\":[\"A\",\"B\"],\"rows\":[[\"{q1}\",\"{q2}\"]]}", part);
        long empty = group(bank, "Rỗng", null, null);
        long q1 = slot(bank, table, "TABLE", "q1", "READING", "DAPAN1");
        long gone = slot(bank, table, "TABLE", "q2", "READING", "DAPAN2");
        long inCard = choice(bank, card, "READING", Map.of());
        long loose = choice(bank, null, "GRAMMAR", Map.of());
        publish(bank).andExpect(status().isOk());
        jdbc.update("update questions set archived_at = now() where id = ?", gone); // lưu trữ sau khi xuất bản: ô trống thiếu câu chỉ bị chặn lúc xuất bản

        var started = start(bank, null);
        String raw = started.toString();
        var ids = new ArrayList<Long>();
        started.get("questions").forEach(q -> ids.add(q.get("id").asLong()));
        assertEquals(java.util.Set.of(q1, inCard, loose), java.util.Set.copyOf(ids));
        var groups = new HashMap<Long, JsonNode>();
        started.get("groups").forEach(g -> groups.put(g.get("id").asLong(), g));
        assertEquals(part, groups.get(card).get("partId").asLong());
        assertEquals("AD", groups.get(card).at("/layout/style").asText());
        assertEquals("Sale", groups.get(card).at("/layout/title").asText());
        assertFalse(groups.get(part).has("layout")); // vắng hẳn, không phải null
        assertFalse(groups.containsKey(empty)); // D-262: nhóm không có câu tự chấm có thể là nhóm của phần Viết
        for (String secret : List.of("DAPAN1", "DAPAN2", "BÍ MẬT", "LỜI KÍN", "accepted", "isCorrect")) {
            assertFalse(raw.contains(secret), secret);
        }
    }

    /** Biến thể chọn từ bố cục của khóa IELTS dùng được ở đề đầu vào và không lộ lựa chọn đúng. */
    @Test
    void matchHeadingsAndWordBankWorkInPlacement() throws Exception {
        long bank = bank(1800);
        long g = group(bank, "Headings", "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"i\",\"text\":\"One\"},{\"id\":\"ii\",\"text\":\"Two\"}]}", null);
        long q = create(CMS + "/banks/" + bank + "/questions", Map.of("type", "MATCH", "variant", "MATCH_HEADINGS", "prompt", "p", "skill", "READING",
                "groupId", g, "payload", Map.of("item", "Paragraph A"), "answerKey", Map.of("option", "ii")));
        publish(bank).andExpect(status().isOk());
        var u = user();
        var started = start(bank, u);
        assertFalse(started.toString().contains("answerKey"));
        assertFalse(started.get("questions").get(0).toString().contains("\"ii\""), started.toString());
        call(MockMvcRequestBuilders.post(PL + "/" + started.get("attemptId").asLong() + "/submit"), u,
                Map.of("answers", List.of(Map.of("questionId", q, "answer", Map.of("value", "ii"))))).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.skills.READING.percent").value(100.0));
    }

    /** Đổi biến thể qua PATCH cũng phải theo luật của tạo mới. */
    @Test
    void patchCannotSwitchToBlockedVariant() throws Exception {
        long bank = bank(1800);
        long q = create(CMS + "/banks/" + bank + "/questions", Map.of("type", "GAP_FILL", "prompt", "p", "skill", "READING",
                "payload", Map.of("text", "I {b1} it.", "gaps", List.of(Map.of("id", "b1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("b1", Map.of("accepted", List.of("x"))))));
        call(patch(CMS + "/questions/" + q), admin, Map.of("variant", "SENTENCE")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.type").exists());
    }

    @Test
    void plainTextLayoutFieldsRejectHtml() throws Exception {
        long bank = bank(1800);
        String evil = "<img src=x onerror=alert(1)>";
        newGroup(bank, Map.of("kind", "CARD", "style", "AD", "title", evil, "html", "<p>a</p>")).andExpect(status().isBadRequest());
        newGroup(bank, Map.of("kind", "TABLE", "header", List.of("A"), "rows", List.of(List.of("- a\n" + evil)))).andExpect(status().isBadRequest());
        newGroup(bank, Map.of("kind", "TABLE", "header", List.of(evil), "rows", List.of(List.of("a")))).andExpect(status().isBadRequest());
        newGroup(bank, Map.of("kind", "FORM", "rows", List.of(Map.of("label", "a", "value", "{q1} " + evil)))).andExpect(status().isBadRequest());
        newGroup(bank, Map.of("kind", "FORM", "rows", List.of(Map.of("label", evil, "slot", "q1")))).andExpect(status().isBadRequest());
    }

    /** Lượt có bố cục vẫn chỉ của chủ: khách không token, sai token, người đăng nhập khác đều bị chặn. */
    @Test
    void othersCannotTouchTheAttempt() throws Exception {
        long bank = bank(1800);
        long card = group(bank, "Text", CARD, null);
        choice(bank, card, "READING", Map.of());
        publish(bank).andExpect(status().isOk());
        var none = Map.of("answers", List.of());

        var owner = user();
        String mine = PL + "/" + start(bank, owner).get("attemptId").asLong();
        var other = user();
        for (String action : List.of("/submit")) {
            int asOther = call(MockMvcRequestBuilders.post(mine + action), other, none).andReturn().getResponse().getStatus();
            int asGuest = call(MockMvcRequestBuilders.post(mine + action), null, none).andReturn().getResponse().getStatus();
            org.junit.jupiter.api.Assertions.assertTrue(List.of(401, 403, 404).contains(asOther), "other " + asOther);
            org.junit.jupiter.api.Assertions.assertTrue(List.of(401, 403, 404).contains(asGuest), "guest " + asGuest);
        }
        int draft = call(put(mine + "/draft"), other, none).andReturn().getResponse().getStatus();
        org.junit.jupiter.api.Assertions.assertTrue(List.of(401, 403, 404).contains(draft), "draft " + draft);
        call(MockMvcRequestBuilders.post(mine + "/submit"), owner, none).andExpect(status().isOk()); // chủ vẫn nộp được
    }

    /** Hồi quy: đề cũ một kỹ năng, một nhóm không tên, không bố cục vẫn xuất bản lại được. */
    @Test
    void oldSingleSkillTestStillPublishes() throws Exception {
        long bank = bank(1800);
        long g = create(CMS + "/banks/" + bank + "/groups", Map.of("passageHtml", "<p>Đọc</p>"));
        choice(bank, g, "READING", Map.of());
        choice(bank, null, "READING", Map.of());
        publish(bank).andExpect(status().isOk());
        call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/unpublish"), admin, null).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());
    }

    /** Mọi câu đã lưu trữ thì đề rỗng: không được xuất bản, vì người làm mở ra không có câu nào. */
    @Test
    void testWithOnlyArchivedQuestionsCannotBePublished() throws Exception {
        long bank = bank(1800);
        long q = choice(bank, null, "READING", Map.of());
        jdbc.update("update questions set archived_at = now() where id = ?", q);
        publish(bank).andExpect(status().isBadRequest());
    }
}
