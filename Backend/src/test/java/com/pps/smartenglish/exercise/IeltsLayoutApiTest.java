package com.pps.smartenglish.exercise;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** D-154, D-157 (FR-EX-05): nhóm có layout (bảng...) và các câu IELTS_* điền slot; kiểm chéo câu-layout; học viên không thấy đáp án. */
class IeltsLayoutApiTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";
    private static final String TABLE = "{\"kind\":\"TABLE\",\"title\":\"Dam facts\",\"header\":[\"Item\",\"Detail\"],"
            + "\"rows\":[[\"Built in\",\"{q1}\"],[\"Height\",\"{q2} metres\"]]}";

    @Autowired FakeStorage storage;

    /** D-161: kiểu IELTS_* chỉ soạn được trong bộ của khóa IELTS. */
    private long ieltsBank() {
        long b = bank(true);
        jdbc.update("update courses set is_ielts = true where id = (select lv.course_id from question_banks qb join topics t on t.id = qb.topic_id"
                + " join course_levels lv on lv.id = t.level_id where qb.id = ?)", b);
        return b;
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private ResultActions group(Account a, long bank, String layout) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("title", "Passage"));
        body.put("layout", json.readTree(layout));
        return postJson(CMS + "/banks/" + bank + "/groups", a, body);
    }

    private long groupId(Account a, long bank, String layout) throws Exception {
        return idOf(group(a, bank, layout).andExpect(status().isCreated()), "id");
    }

    private ResultActions question(Account a, long bank, long group, String type, Map<String, Object> payload, Map<String, Object> key) throws Exception {
        return postJson(CMS + "/banks/" + bank + "/questions", a,
                Map.of("type", type, "prompt", "p", "groupId", group, "payload", payload, "answerKey", key));
    }

    /** GAP_FILL Cách B: một chỗ trống (slot) của nhóm, gõ chữ. */
    private ResultActions slot(Account a, long bank, long group, String variant, String slot, Integer maxWords, Map<String, Object> key) throws Exception {
        var payload = new java.util.HashMap<String, Object>(Map.of("slot", slot, "mode", "TYPE"));
        if (maxWords != null) {
            payload.put("maxWords", maxWords);
        }
        return postJson(CMS + "/banks/" + bank + "/questions", a,
                Map.of("type", "GAP_FILL", "variant", variant, "prompt", "p", "groupId", group, "payload", payload, "answerKey", key));
    }

    /** MATCH Cách B: một mục của nhóm, chọn một lựa chọn trong bố cục OPTIONS hoặc MAP. */
    private ResultActions match(Account a, long bank, long group, String variant, String item, String option) throws Exception {
        var body = new java.util.HashMap<String, Object>(Map.of("type", "MATCH", "prompt", "p", "groupId", group,
                "payload", Map.of("item", item), "answerKey", Map.of("option", option)));
        if (variant != null) {
            body.put("variant", variant);
        }
        return postJson(CMS + "/banks/" + bank + "/questions", a, body);
    }

    private ResultActions patchGroup(Account a, long group, String body) throws Exception {
        return send(patch(CMS + "/groups/" + group).contentType(MediaType.APPLICATION_JSON).content(body), a.accessToken());
    }

    private long readyImage(Account a) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", out);
        var permit = json.readTree(postJson(CMS + "/media/images", a, Map.of("contentType", "image/png")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        storage.put(permit.get("fields").get("key").asText(), out.toByteArray());
        long id = permit.get("assetId").asLong();
        postJson(CMS + "/media/" + id + "/complete", a, null).andExpect(status().isOk());
        return id;
    }

    private BigDecimal credit(long attempt, long q) {
        return jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", BigDecimal.class, attempt, q);
    }

    @Test
    void tableGroupWithTwoQuestionsEndToEnd() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        long g = groupId(admin, bank, TABLE);
        long q1 = idOf(slot(admin, bank, g, "TABLE", "q1", 2, Map.of("accepted", List.of("1990", "nineteen ninety")))
                .andExpect(status().isCreated()), "id");
        long q2 = idOf(slot(admin, bank, g, "TABLE", "q2", null, Map.of("accepted", List.of("120"))).andExpect(status().isCreated()), "id");

        var u = student(0);
        getJson("/api/banks/" + bank, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.groups[0].layout.kind").value("TABLE"))
                .andExpect(jsonPath("$.groups[0].layout.rows[0][1]").value("{q1}"))
                .andExpect(jsonPath("$.questions[0].payload.slot").value("q1"))
                .andExpect(content().string(not(containsString("accepted"))))
                .andExpect(content().string(not(containsString("answerKey"))))
                .andExpect(content().string(not(containsString("nineteen"))));

        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                Map.of("questionId", q1, "answer", Map.of("value", " 1990 ")),
                Map.of("questionId", q2, "answer", Map.of("value", "130"))))).andExpect(status().isOk());
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, q1)));
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, q2)));
        getJson("/api/attempts/" + attempt, u).andExpect(status().isOk())
                .andExpect(jsonPath("$.results[1].correctAnswer.accepted[0]").value("120"));
    }

    @Test
    void layoutAndSlotMismatchesAreRejected() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        long g = groupId(admin, bank, TABLE);
        Map<String, Object> key = Map.of("accepted", List.of("x"));

        slot(admin, bank, g, "TABLE", "q9", null, key).andExpect(status().isBadRequest()); // slot không có trong layout
        slot(admin, bank, g, "NOTE", "q1", null, key).andExpect(status().isBadRequest()); // sai kiểu layout
        match(admin, bank, g, "MAP", "Café", "A").andExpect(status().isBadRequest()); // nhóm TABLE không có bố cục MAP
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "GAP_FILL", "variant", "TABLE", "prompt", "p", "payload", Map.of("slot", "q1", "mode", "TYPE"),
                "answerKey", key)).andExpect(status().isBadRequest()); // thiếu nhóm
        slot(admin, bank, g, "TABLE", "q1", null, key).andExpect(status().isCreated());
        slot(admin, bank, g, "TABLE", "q1", null, key).andExpect(status().isBadRequest()); // slot đã có câu khác

        // đổi layout làm mất slot của câu đang dùng
        patchGroup(admin, g, "{\"layout\":{\"kind\":\"FLOW\",\"steps\":[\"Start {q1}\",\"End\"]}}").andExpect(status().isBadRequest());
        patchGroup(admin, g, "{\"layout\":{\"kind\":\"TABLE\",\"header\":[\"A\"],\"rows\":[[\"{q2}\"]]}}").andExpect(status().isBadRequest());
        patchGroup(admin, g, "{\"layout\":null}").andExpect(status().isBadRequest());
        patchGroup(admin, g, "{\"layout\":{\"kind\":\"TABLE\",\"header\":[\"A\"],\"rows\":[[\"{q1}\"],[\"{q2}\"]]}}").andExpect(status().isOk());
    }

    @Test
    void invalidLayoutsAreRejectedAndLimitsHold() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        List<String> bad = new ArrayList<>(List.of(
                "{\"kind\":\"TABLE\",\"header\":[\"A\",\"B\"],\"rows\":[[\"{q1}\"]]}", // hàng thiếu ô
                "{\"kind\":\"TABLE\",\"header\":[\"A\"],\"rows\":[[\"no slot\"]]}", // không có chỗ trống
                "{\"kind\":\"TABLE\",\"header\":[\"A\"],\"rows\":[[\"{q1}\"],[\"{q1}\"]]}", // slot lặp
                "{\"kind\":\"WHATEVER\"}",
                "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"x\"}]}", // dưới 2 lựa chọn
                "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"x\"},{\"id\":\"a\",\"text\":\"y\"}]}", // id lặp không phân biệt hoa thường
                "{\"kind\":\"OPTIONS\",\"options\":[{\"id\":\"A\",\"text\":\"<b>x</b>\"},{\"id\":\"B\",\"text\":\"y\"}]}", // HTML trong chữ thuần
                "{\"kind\":\"OPTIONS\",\"extra\":1,\"options\":[{\"id\":\"A\",\"text\":\"x\"},{\"id\":\"B\",\"text\":\"y\"}]}",
                "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"q1\",\"value\":\"Tom\"}]}", // vừa slot vừa value
                "{\"kind\":\"DIAGRAM\",\"assetId\":999999999,\"points\":[{\"slot\":\"q1\",\"x\":10,\"y\":10}]}", // ảnh không có
                "{\"kind\":\"FLOW\",\"steps\":" + json.writeValueAsString(java.util.Collections.nCopies(51, "step {q1}")) + "}")); // vượt 50 hàng
        bad.add("{\"kind\":\"TABLE\",\"header\":" + json.writeValueAsString(java.util.Collections.nCopies(11, "h"))
                + ",\"rows\":[[\"{q1}\"]]}"); // vượt 10 cột
        for (String layout : bad) {
            group(admin, bank, layout).andExpect(status().isBadRequest());
        }
    }

    @Test
    void everyLayoutKindIsAcceptedAndOptionAnswersAreCheckedAgainstLayout() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        long img = readyImage(admin);
        for (String layout : List.of(
                "{\"kind\":\"TEXT\",\"html\":\"<p>The {q1} is big. <script>x()</script></p>\"}",
                "{\"kind\":\"TEXT\",\"html\":\"<p>A {q1} B {q2}</p>\",\"bank\":{\"words\":[{\"id\":\"w1\",\"text\":\"cat\"},{\"id\":\"w2\",\"text\":\"dog\"}],\"reuse\":false}}",
                "{\"kind\":\"NOTE\",\"title\":\"Notes\",\"lines\":[{\"html\":\"<p>Name: {q1}</p>\"}]}",
                "{\"kind\":\"FLOW\",\"steps\":[\"Mix {q1}\",\"Bake\"]}",
                "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"q1\"},{\"label\":\"City\",\"value\":\"Hanoi\"}]}",
                "{\"kind\":\"DIAGRAM\",\"assetId\":" + img + ",\"points\":[{\"slot\":\"q1\",\"x\":10,\"y\":20.5}]}",
                "{\"kind\":\"MAP\",\"assetId\":" + img + ",\"points\":[{\"id\":\"A\",\"x\":1,\"y\":2},{\"id\":\"B\",\"x\":50,\"y\":60}]}")) {
            group(admin, bank, layout).andExpect(status().isCreated()).andExpect(content().string(not(containsString("<script"))));
        }

        long g = groupId(admin, bank, "{\"kind\":\"OPTIONS\",\"title\":\"List of headings\",\"options\":[{\"id\":\"i\",\"text\":\"First\"},"
                + "{\"id\":\"ii\",\"text\":\"Second\"}],\"reuse\":false}");
        match(admin, bank, g, "MATCH_HEADINGS", "Paragraph B", "iii").andExpect(status().isBadRequest());
        match(admin, bank, g, "MATCH_HEADINGS", "Paragraph B", "II").andExpect(status().isBadRequest()); // id so nguyên văn (D-202)
        long q = idOf(match(admin, bank, g, "MATCH_HEADINGS", "Paragraph B", "ii").andExpect(status().isCreated()), "id");
        var u = student(0);
        long attempt = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(Map.of("questionId", q, "answer", Map.of("value", "ii")))))
                .andExpect(status().isOk());
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, q)));
        long wrongCase = idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + wrongCase + "/submit", u, Map.of("answers", List.of(Map.of("questionId", q, "answer", Map.of("value", "II")))))
                .andExpect(status().isOk());
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(wrongCase, q)));
    }

    @Test
    void optionsLayoutDisplayAndMapPointsAreValidated() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        String five = "[{\"id\":\"A\",\"text\":\"a\"},{\"id\":\"B\",\"text\":\"b\"},{\"id\":\"C\",\"text\":\"c\"},{\"id\":\"D\",\"text\":\"d\"},{\"id\":\"E\",\"text\":\"e\"}]";
        group(admin, bank, "{\"kind\":\"OPTIONS\",\"display\":\"GRID\",\"options\":" + five + "}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.layout.display").value("GRID"));
        group(admin, bank, "{\"kind\":\"OPTIONS\",\"display\":\"LIST\",\"options\":" + five + "}").andExpect(status().isCreated());
        group(admin, bank, "{\"kind\":\"OPTIONS\",\"options\":" + five + "}").andExpect(status().isCreated());
        group(admin, bank, "{\"kind\":\"OPTIONS\",\"display\":\"GRID\",\"options\":" + five.replace("]", ",{\"id\":\"F\",\"text\":\"f\"}]") + "}")
                .andExpect(status().isBadRequest()); // bảng tối đa 5 lựa chọn
        group(admin, bank, "{\"kind\":\"OPTIONS\",\"display\":\"TABLE\",\"options\":" + five + "}").andExpect(status().isBadRequest());
        long img = readyImage(admin);
        group(admin, bank, "{\"kind\":\"MAP\",\"assetId\":" + img + ",\"options\":[{\"id\":\"A\",\"x\":1,\"y\":2},{\"id\":\"B\",\"x\":5,\"y\":6}]}")
                .andExpect(status().isBadRequest()); // MAP dùng points, không còn options
        long g = groupId(admin, bank, "{\"kind\":\"MAP\",\"assetId\":" + img + ",\"points\":[{\"id\":\"A\",\"x\":1,\"y\":2},{\"id\":\"B\",\"x\":5,\"y\":6}]}");
        match(admin, bank, g, "MAP", "Café", "C").andExpect(status().isBadRequest());
        match(admin, bank, g, "MAP", "Café", "b").andExpect(status().isBadRequest());
        match(admin, bank, g, "MAP", "Café", "B").andExpect(status().isCreated());
        match(admin, bank, g, "MATCH_INFO", "Café", "B").andExpect(status().isBadRequest()); // biến thể OPTIONS cần nhóm OPTIONS

        // D-218: chữ cái in sẵn trên ảnh thì điểm không có tọa độ; thiếu một trong hai, hoặc sơ đồ thiếu tọa độ thì từ chối.
        String printed = "{\"kind\":\"MAP\",\"assetId\":" + img + ",\"points\":[{\"id\":\"A\"},{\"id\":\"B\"}]}";
        group(admin, bank, printed).andExpect(status().isCreated()).andExpect(jsonPath("$.layout.points[0].id").value("A"))
                .andExpect(jsonPath("$.layout.points[0].x").doesNotExist());
        match(admin, bank, groupId(admin, bank, printed), "MAP", "Café", "B").andExpect(status().isCreated());
        group(admin, bank, printed.replace("{\"id\":\"B\"}", "{\"id\":\"B\",\"x\":5}")).andExpect(status().isBadRequest());
        group(admin, bank, "{\"kind\":\"DIAGRAM\",\"assetId\":" + img + ",\"points\":[{\"slot\":\"q1\"}]}").andExpect(status().isBadRequest());
    }

    @Test
    void listeningTypesNeedGroupAudio() throws Exception {
        var admin = admin();
        long bank = ieltsBank();
        long g = idOf(postJson(CMS + "/banks/" + bank + "/groups", admin, Map.of("title", "Audio")).andExpect(status().isCreated()), "id");
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "GAP_FILL", "variant", "DICTATION", "prompt", "p", "groupId", g,
                "payload", Map.of("gaps", List.of(Map.of("id", "1", "mode", "TYPE", "maxWords", 6))),
                "answerKey", Map.of("gaps", Map.of("1", Map.of("accepted", List.of("It is a nice day."))))))
                .andExpect(status().isBadRequest()); // nhóm chưa có audio
    }
}
