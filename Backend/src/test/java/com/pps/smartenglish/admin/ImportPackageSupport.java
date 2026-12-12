package com.pps.smartenglish.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Hàm dùng chung của test gói nhập pps-bank/1 (PR 7b). */
abstract class ImportPackageSupport extends ApiTestBase {

    static final String PASSWORD = "Password123!";
    static final String CMS = "/api/admin/cms";

    /** Bộ vừa tạo cùng khóa học của nó (cần để dựng lớp/bài giao). */
    record Bank(long id, long course) {}

    static Map<String, Object> m(Object... kv) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            out.put((String) kv[i], kv[i + 1]);
        }
        return out;
    }

    static Map<String, Object> pkg(List<?> parts, List<?> groups, List<?> questions) {
        return m("format", "pps-bank/1", "parts", parts, "groups", groups, "questions", questions);
    }

    static Map<String, Object> pkgOf(Map<String, Object>... questions) {
        return pkg(List.of(), List.of(), List.of(questions));
    }

    long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    Account admin() throws Exception {
        return withRole("ADMIN");
    }

    Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    Bank newBank(Account a) throws Exception {
        long c = insert("courses", Map.of("slug", "pk-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long id = body(call(MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/banks"), a,
                Map.of("title", "Bộ " + UUID.randomUUID(), "isTrial", false))).get("id").asLong();
        return new Bank(id, c);
    }

    long bank(Account a) throws Exception {
        return newBank(a).id();
    }

    ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    ResultActions previewRaw(Account a, long bank, byte[] data, String filename) throws Exception {
        MockMultipartHttpServletRequestBuilder req = MockMvcRequestBuilders.multipart(CMS + "/banks/" + bank + "/imports/preview");
        return send(req.file(new MockMultipartFile("file", filename, "application/json", data)), a.accessToken());
    }

    ResultActions previewJson(Account a, long bank, Object pkg) throws Exception {
        return previewRaw(a, bank, json.writeValueAsBytes(pkg), "bo.json");
    }

    ResultActions confirmJson(Account a, long bank, Object pkg, String mode, List<String> skip) throws Exception {
        Map<String, Object> body = m("source", "JSON", "mode", mode, "pkg", pkg);
        if (skip != null) {
            body.put("skip", skip);
        }
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), a, body);
    }

    ResultActions confirmJson(Account a, long bank, Object pkg) throws Exception {
        return confirmJson(a, bank, pkg, "ALL_OR_NOTHING", null);
    }

    /** Dòng xem trước theo khóa. */
    static JsonNode row(JsonNode preview, String key) {
        for (JsonNode r : preview.get("rows")) {
            if (key.equals(r.path("key").asText(null))) {
                return r;
            }
        }
        throw new AssertionError("không có dòng " + key + " trong " + preview);
    }

    // ---- mẫu câu hợp lệ ----

    static Map<String, Object> choiceOne(String key, String prompt) {
        return m("key", key, "type", "CHOICE_ONE", "prompt", prompt, "choices", List.of(
                m("label", "A", "content", "a", "isCorrect", true), m("label", "B", "content", "b", "isCorrect", false)));
    }

    /** Một câu hợp lệ cho mỗi kiểu nhập được (trừ SPEAKING_REFLEX), khóa K1..K11. */
    static List<Map<String, Object>> oneOfEachType() {
        List<Map<String, Object>> out = new ArrayList<>();
        out.add(choiceOne("K1", "Chọn một"));
        out.add(m("key", "K2", "type", "CHOICE_MANY", "prompt", "Chọn nhiều", "payload", m("scoring", "PARTIAL"), "choices", List.of(
                m("label", "A", "content", "a", "isCorrect", true), m("label", "B", "content", "b", "isCorrect", true),
                m("label", "C", "content", "c", "isCorrect", false))));
        out.add(m("key", "K3", "type", "TRUE_FALSE", "variant", "TF", "prompt", "Trời xanh.", "answerKey", m("value", "TRUE")));
        out.add(m("key", "K4", "type", "GAP_FILL", "prompt", "Điền", "payload", m("text", "I {1} home.", "gaps", List.of(m("id", "1", "mode", "TYPE"))),
                "answerKey", m("gaps", m("1", m("accepted", List.of("am"))))));
        out.add(m("key", "K5", "type", "MATCH", "prompt", "Nối", "payload", m("items", List.of(m("id", "1", "text", "x")),
                "options", List.of(m("id", "A", "text", "y")), "reuse", false, "scoring", "PARTIAL"), "answerKey", m("matches", m("1", "A"))));
        out.add(m("key", "K6", "type", "ORDER", "prompt", "Sắp xếp", "payload", m("units", List.of(m("id", "u1", "text", "has"), m("id", "u2", "text", "been")),
                "join", "SPACE"), "answerKey", m("accepted", List.of("has been"))));
        out.add(m("key", "K7", "type", "FIX_ERROR", "prompt", "Sửa lỗi", "payload", m("tokens", List.of("I", "goed", "home")),
                "answerKey", m("position", 1, "corrections", List.of("went"))));
        out.add(m("key", "K8", "type", "REWRITE", "prompt", "Viết lại", "payload", m("sentence", "He is tall."), "answerKey", m("accepted", List.of("He is tall."))));
        out.add(m("key", "K9", "type", "WRITING", "prompt", "Viết", "payload", m("task", "Write about your day.", "requiredWords", 50)));
        out.add(m("key", "K10", "type", "SPEAKING", "prompt", "Nói", "payload", m("part", 1, "prompt", "Tell me about your hometown.", "maxSeconds", 30)));
        out.add(m("key", "K11", "type", "PICK_IN_TEXT", "prompt", "Chọn", "payload", m("tokens", List.of("She", "has", "lived", "here"), "select", "WORD",
                "scoring", "PARTIAL"), "answerKey", m("spans", List.of(m("start", 1, "end", 2)))));
        return out;
    }
}
