package com.pps.smartenglish.placement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.charset.StandardCharsets;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-261 (FR-TEST-01, FR-ADM-06): đề đầu vào có phiếu, bảng, đoạn ngắn. */
class PlacementLayoutTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String PL = "/api/placement/attempts";

    @Autowired FakeStorage storage;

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

    private long readyImage() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", out);
        var permit = body(call(MockMvcRequestBuilders.post(CMS + "/media/images"), admin, Map.of("contentType", "image/png"))
                .andExpect(status().isCreated()));
        storage.put(permit.get("fields").get("key").asText(), out.toByteArray());
        long id = permit.get("assetId").asLong();
        call(MockMvcRequestBuilders.post(CMS + "/media/" + id + "/complete"), admin, null).andExpect(status().isOk());
        return id;
    }

    @Test
    void publishesTableFormCardAndReturnsLayoutWithoutAnswers() throws Exception {
        long bank = bank(1800);
        long form = group(bank, "Good Moves", "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"q1\"},"
                + "{\"label\":\"Near\",\"value\":\"close to {q2}\"}]}", null);
        long q1 = slot(bank, form, "FORM", "q1", "LISTENING", "zebrafish");
        long q2 = slot(bank, form, "FORM", "q2", "LISTENING", "lighthouse"); // slot nằm trong value
        long table = group(bank, "Table", "{\"kind\":\"TABLE\",\"header\":[\"Item\",\"Detail\"],\"rows\":[[\"- a\\n- b\",\"{q3}\"]]}", null);
        long q3 = slot(bank, table, "TABLE", "q3", "READING", "pineapple");
        long part = group(bank, "Texts", null, null);
        long card = group(bank, "Text 1", "{\"kind\":\"CARD\",\"style\":\"SIGN\",\"html\":"
                + "\"<p onerror=\\\"x()\\\">No entry<script>alert(1)</script><img src=x onerror=alert(2)></p>\"}", part);
        choice(bank, card, "READING", Map.of());
        publish(bank).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));

        var u = user();
        var res = call(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()), u, PlacementStartBody.of(bank)).andExpect(status().isCreated());
        String raw = res.andReturn().getResponse().getContentAsString();
        var started = json.readTree(raw);
        var layouts = new HashMap<Long, JsonNode>();
        started.get("groups").forEach(g -> layouts.put(g.get("id").asLong(), g.get("layout")));
        assertEquals("close to {q2}", layouts.get(form).get("rows").get(1).get("value").asText());
        assertEquals("- a\n- b", layouts.get(table).get("rows").get(0).get(0).asText());
        assertEquals("<p>No entry</p>", layouts.get(card).get("html").asText());
        assertEquals(null, layouts.get(part));
        for (String secret : List.of("zebrafish", "lighthouse", "pineapple", "BÍ MẬT", "answerKey", "accepted", "isCorrect",
                "transcript", "script", "onerror")) {
            assertFalse(raw.contains(secret), secret);
        }

        var answers = new ArrayList<Map<String, Object>>();
        answers.add(Map.of("questionId", q1, "answer", Map.of("value", "zebrafish")));
        answers.add(Map.of("questionId", q2, "answer", Map.of("value", "wrong")));
        answers.add(Map.of("questionId", q3, "answer", Map.of("value", "pineapple")));
        call(MockMvcRequestBuilders.post(PL + "/" + started.get("attemptId").asLong() + "/submit"), u, Map.of("answers", answers))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.skills.LISTENING.percent").value(50.0))
                .andExpect(jsonPath("$.result.skills.READING.total").value(2))
                .andExpect(jsonPath("$.result.skills.READING.percent").value(50.0));
    }

    @Test
    void placementStillRejectsIeltsVariantsWithoutLayout() throws Exception {
        long bank = bank(1800);
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, Map.of("type", "GAP_FILL", "variant", "SHORT",
                "prompt", "Where ___?", "skill", "READING", "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("x"))))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.type").exists());
    }

    @Test
    void repeatedSlotAcrossFormRowsIsRejected() throws Exception {
        long bank = bank(1800);
        var layout = json.readTree("{\"kind\":\"FORM\",\"rows\":[{\"label\":\"a\",\"slot\":\"q1\"},{\"label\":\"b\",\"value\":\"{q1}\"}]}");
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, Map.of("title", "F", "layout", layout))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.layout").exists());
    }

    @Test
    void videoGroupCannotBePublished() throws Exception {
        long bank = bank(1800);
        long g = create(CMS + "/banks/" + bank + "/groups", Map.of("title", "Clip", "videoYoutube", "dQw4w9WgXcQ", "videoDurationSec", 60));
        choice(bank, g, "LISTENING", Map.of());
        publish(bank).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.groups", containsString("Clip")));
    }

    @Test
    void unboundSlotCannotBePublished() throws Exception {
        long bank = bank(1800);
        long form = group(bank, "Good Moves", "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"q1\"},"
                + "{\"label\":\"Near\",\"value\":\"close to {q2}\"}]}", null);
        slot(bank, form, "FORM", "q1", "LISTENING", "a");
        String error = publish(bank).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(error).contains("Good Moves: q2").doesNotContain("q1");

        long q2 = slot(bank, form, "FORM", "q2", "LISTENING", "b");
        publish(bank).andExpect(status().isOk());

        jdbc.update("update questions set archived_at = now() where id = ?", q2); // câu lưu trữ không tính là đã gắn
        publish(bank).andExpect(status().isBadRequest());
    }

    @Test
    void partMixingSkillsCannotBePublished() throws Exception {
        long bank = bank(1800);
        long part = group(bank, "Mixed part", null, null);
        long child = group(bank, "Child", null, part);
        choice(bank, part, "LISTENING", Map.of());
        long other = choice(bank, child, "READING", Map.of());
        choice(bank, null, "GRAMMAR", Map.of()); // ngoài nhóm: không kiểm
        publish(bank).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.groups", containsString("Mixed part")));

        jdbc.update("update questions set archived_at = now() where id = ?", other);
        publish(bank).andExpect(status().isOk());
    }

    @Test
    void imageLinksLiveAsLongAsTheAttempt() throws Exception {
        long bank = bank(3 * 3600); // dài hơn TTL mặc định 120 phút
        long img = readyImage();
        String tag = "<p>x<img data-asset-id=\"" + img + "\" alt=\"a\"></p>";
        long g = create(CMS + "/banks/" + bank + "/groups", Map.of("title", "P", "passageHtml", tag,
                "layout", Map.of("kind", "CARD", "style", "PLAIN", "html", tag)));
        long map = group(bank, "Map", "{\"kind\":\"MAP\",\"assetId\":" + img + ",\"points\":[{\"id\":\"A\"},{\"id\":\"B\"}]}", null);
        long q = choice(bank, g, "READING", Map.of("promptHtml", tag));
        choice(bank, map, "READING", Map.of());
        call(put(CMS + "/questions/" + q + "/media"), admin, Map.of("items", List.of(Map.of("assetId", img, "role", "INLINE", "displaySize", "MD", "altText", "a"))))
                .andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());

        String raw = call(MockMvcRequestBuilders.post(PL).header("X-Real-IP", newIp()), user(), PlacementStartBody.of(bank))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var links = java.util.regex.Pattern.compile("\\?ttl=(\\d+)").matcher(raw);
        int count = 0;
        while (links.find()) {
            count++;
            assertEquals(3 * 3600 + 300, Integer.parseInt(links.group(1)), raw);
        }
        assertTrue(count >= 5, raw); // passage, bố cục CARD, bản đồ, đề, ảnh câu
    }
}
