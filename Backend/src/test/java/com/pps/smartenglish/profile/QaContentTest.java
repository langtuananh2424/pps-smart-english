package com.pps.smartenglish.profile;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** #130, FR-GOAL-01: Phòng Đào tạo sửa chữ của bộ Q&A và bảng quy đổi trình độ tự chọn sang band trong CMS. */
class QaContentTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms/qa";

    @AfterEach
    void reset() {
        jdbc.update("delete from qa_settings");
    }

    private Account staff(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions save(Account a, Object body) throws Exception {
        return send(put(CMS).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    /** Bản đang dùng, lấy từ GET của CMS, làm điểm xuất phát cho mỗi lần sửa. */
    private ObjectNode current(Account a) throws Exception {
        var view = (ObjectNode) json.readTree(send(get(CMS), a.accessToken()).andReturn().getResponse().getContentAsString());
        var body = json.createObjectNode();
        body.set("content", view.get("content"));
        body.set("selfLevelBand", view.get("selfLevelBand"));
        return body;
    }

    private static Map<String, Object> qa(String level) {
        var m = new HashMap<String, Object>();
        m.put("selfLevel", level);
        m.put("goals", List.of("IELTS_CERT"));
        m.put("targetBand", 6.0);
        m.put("weeklyHours", "H3_5");
        m.put("skills", List.of("LISTENING"));
        return m;
    }

    @Test
    void defaultsArePublicAndNeedNoSetup() throws Exception {
        mvc.perform(get("/api/qa/content")).andExpect(status().isOk())
                .andExpect(jsonPath("$.steps", hasSize(4))).andExpect(jsonPath("$.selfLevels", hasSize(4)))
                .andExpect(jsonPath("$.goals", hasSize(5))).andExpect(jsonPath("$.weeklyHours", hasSize(4)))
                .andExpect(jsonPath("$.skills", hasSize(4))).andExpect(jsonPath("$.selfLevels[0].code").value("MAT_GOC"))
                .andExpect(jsonPath("$.selfLevels[0].enabled").value(true));
        var editor = staff("EDITOR");
        send(get(CMS), editor.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.customized").value(false))
                .andExpect(jsonPath("$.selfLevelBand", hasSize(4))).andExpect(jsonPath("$.selfLevelBand[1].level").value("CO_BAN"))
                .andExpect(jsonPath("$.selfLevelBand[1].band").value(3.0));
    }

    @Test
    void editorChangesTextsOrderAndBandsWhichGuestsSeeAndSuggestionsUse() throws Exception {
        var editor = staff("EDITOR");
        var body = current(editor);
        var content = (ObjectNode) body.get("content");
        ((ObjectNode) content.withArray("steps").get(0)).put("title", "  Bạn đang ở mức nào?  ");
        ArrayNode goals = content.withArray("goals");
        var first = goals.remove(0);
        goals.add(first); // IELTS_CERT xuống cuối
        ((ObjectNode) goals.get(0)).put("label", "Đi du học").put("enabled", false);
        ((ObjectNode) body.withArray("selfLevelBand").get(1)).put("band", 4.5);
        ((ObjectNode) body.withArray("selfLevelBand").get(2)).put("band", 4.5);

        save(editor, body).andExpect(status().isOk()).andExpect(jsonPath("$.customized").value(true))
                .andExpect(jsonPath("$.updatedAt").exists());
        mvc.perform(get("/api/qa/content")).andExpect(jsonPath("$.steps[0].title").value("Bạn đang ở mức nào?"))
                .andExpect(jsonPath("$.goals[4].code").value("IELTS_CERT")).andExpect(jsonPath("$.goals[0].label").value("Đi du học"))
                .andExpect(jsonPath("$.goals[0].enabled").value(false));
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'QA_CONTENT' and action = 'UPDATE'"));

        // gợi ý của khách dùng bảng quy đổi mới
        post("/api/catalog/course-suggestions", qa("CO_BAN"), newIp()).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBand").value(4.5));
        // học viên chưa làm kiểm tra đầu vào: cũng theo bảng mới
        var learner = register(newEmail(), PASSWORD);
        send(put("/api/me/qa").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(qa("CO_BAN"))), learner.accessToken())
                .andExpect(status().isOk());
        send(get("/api/me/course-suggestions"), learner.accessToken()).andExpect(jsonPath("$.currentBand").value(4.5));

        // lựa chọn đã ẩn vẫn nhận khi lưu câu trả lời (câu trả lời cũ không mất giá trị)
        var hidden = qa("CO_BAN");
        hidden.put("goals", List.of("STUDY_ABROAD"));
        send(put("/api/me/qa").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(hidden)), learner.accessToken())
                .andExpect(status().isOk());

        // khôi phục mặc định
        send(delete(CMS), editor.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.customized").value(false))
                .andExpect(jsonPath("$.selfLevelBand[1].band").value(3.0));
        send(delete(CMS), editor.accessToken()).andExpect(status().isOk()); // idempotent
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'QA_CONTENT' and action = 'RESET'"));
        mvc.perform(get("/api/qa/content")).andExpect(jsonPath("$.goals[0].code").value("IELTS_CERT"));
    }

    @Test
    void rejectsBrokenConfig() throws Exception {
        var editor = staff("EDITOR");

        var unknown = current(editor);
        ((ObjectNode) unknown.withObject("content").withArray("skills").get(0)).put("code", "GRAMMAR");
        save(editor, unknown).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.skills").exists());

        var missing = current(editor);
        missing.withObject("content").withArray("weeklyHours").remove(0);
        save(editor, missing).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.weeklyHours").exists());

        var dup = current(editor);
        ((ObjectNode) dup.withObject("content").withArray("goals").get(1)).put("code", "IELTS_CERT");
        save(editor, dup).andExpect(status().isBadRequest());

        var allHidden = current(editor);
        allHidden.withObject("content").withArray("selfLevels").forEach(o -> ((ObjectNode) o).put("enabled", false));
        save(editor, allHidden).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.selfLevels").exists());

        var blankLabel = current(editor);
        ((ObjectNode) blankLabel.withObject("content").withArray("goals").get(0)).put("label", " ");
        save(editor, blankLabel).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"));

        var threeSteps = current(editor);
        threeSteps.withObject("content").withArray("steps").remove(3);
        save(editor, threeSteps).andExpect(status().isBadRequest());

        for (String band : List.of("9.5", "-1", "3.25")) {
            var bad = current(editor);
            ((ObjectNode) bad.withArray("selfLevelBand").get(1)).put("band", new java.math.BigDecimal(band));
            save(editor, bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.selfLevelBand").exists());
        }
        var decreasing = current(editor);
        ((ObjectNode) decreasing.withArray("selfLevelBand").get(3)).put("band", 2.0); // Khá thấp hơn Cơ bản
        save(editor, decreasing).andExpect(status().isBadRequest());

        assertEquals(0, count("select count(*) from qa_settings"));
    }

    @Test
    void onlyContentEditorsCanEdit() throws Exception {
        var learner = register(newEmail(), PASSWORD);
        send(get(CMS), learner.accessToken()).andExpect(status().isForbidden());
        send(get(CMS), staff("SUPPORT").accessToken()).andExpect(status().isForbidden());
        mvc.perform(get(CMS)).andExpect(status().isUnauthorized());
        var editor = staff("EDITOR");
        var body = current(editor);
        save(staff("TEACHER"), body).andExpect(status().isForbidden());
        send(delete(CMS), learner.accessToken()).andExpect(status().isForbidden());
    }
}
