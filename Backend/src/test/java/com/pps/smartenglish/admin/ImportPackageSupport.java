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

    /** DB dùng chung: đề đầu vào lớp khác để lại đang xuất bản sẽ chặn việc PUT bảng band chung (#270). */
    @org.junit.jupiter.api.BeforeEach
    void draftLeftoverPlacementBanks() {
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
    }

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
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ? on conflict do nothing", u.id(), role);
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

    long countRows(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    /** Media READY (hoặc trạng thái khác) chèn thẳng; trả mã "M{id}". */
    String mediaCode(String kind, String status) {
        long user = jdbc.queryForObject("select min(id) from users", Long.class);
        Map<String, Object> cols = new LinkedHashMap<>(m("kind", kind, "status", status, "storage_key", "media/" + UUID.randomUUID(),
                "mime", "IMAGE".equals(kind) ? "image/webp" : "audio/mpeg", "size_bytes", 1000L, "uploaded_by", user));
        if ("IMAGE".equals(kind)) {
            cols.put("width", 40);
            cols.put("height", 30);
        } else {
            cols.put("duration_ms", 1000);
        }
        return "M" + insert("media_assets", cols);
    }

    long questionId(long bank, String key) {
        return jdbc.queryForObject("select id from questions where bank_id = ? and external_key = ?", Long.class, bank, key);
    }

    long groupId(long bank, String key) {
        return jdbc.queryForObject("select id from question_groups where bank_id = ? and external_key = ?", Long.class, bank, key);
    }

    /** Tám bảng có khóa ngoại tới questions mà "đã có lượt làm" phải tính (bulk-import-spec mục 4). */
    static final List<String> USAGE_TABLES = List.of("student_answers", "writing_sessions", "speaking_submissions", "assignments",
            "regrade_runs", "attempt_question_checks", "attempt_questions", "script_views");

    /** Ghi một dòng tham chiếu câu q vào bảng table như dữ liệu học viên thật để câu thành "đã có lượt làm". */
    void markUsed(String table, Bank bank, long q) throws Exception {
        long learner = register(newEmail(), PASSWORD).id();
        var now = java.sql.Timestamp.from(java.time.Instant.now());
        switch (table) {
            case "writing_sessions" -> insert(table, m("user_id", learner, "question_id", q, "turns", jsonb("[]")));
            case "speaking_submissions" -> insert(table, m("user_id", learner, "question_id", q, "object_key", "sp/" + UUID.randomUUID(),
                    "max_seconds", 30, "max_bytes", 1000L, "upload_expires_at", now));
            case "regrade_runs" -> insert(table, m("question_id", q, "question_version", 99, "requested_by", learner));
            case "assignments" -> {
                long cls = insert("classes", m("course_id", bank.course(), "name", "Lớp", "starts_on", java.sql.Date.valueOf("2026-01-01"),
                        "ends_on", java.sql.Date.valueOf("2027-01-01"), "mode", "ONLINE", "capacity", 10));
                insert(table, m("class_id", cls, "bank_id", bank.id(), "question_id", q, "due_at", now, "created_by", learner));
            }
            default -> {
                long attempt = insert("student_exercise_attempts", m("user_id", learner, "bank_id", bank.id()));
                Map<String, Object> cols = m("attempt_id", attempt, "question_id", q);
                if ("attempt_questions".equals(table)) {
                    cols.put("sort_order", 1);
                }
                if ("script_views".equals(table)) {
                    cols.put("user_id", learner);
                    cols.put("viewed_at", now);
                }
                if ("attempt_questions".equals(table)) { // khóa chính ghép, không có cột id
                    new SimpleJdbcInsert(jdbc).withTableName(table).usingColumns(cols.keySet().toArray(String[]::new)).execute(cols);
                } else {
                    insert(table, cols);
                }
            }
        }
    }

    /** jsonb cho SimpleJdbcInsert. */
    static Object jsonb(String value) {
        try {
            var o = new org.postgresql.util.PGobject();
            o.setType("jsonb");
            o.setValue(value);
            return o;
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Mọi thông báo lỗi của một dòng xem trước, nối lại để so chứa. */
    static String messages(JsonNode row) {
        StringBuilder out = new StringBuilder();
        row.path("errors").forEach(e -> out.append(e.path("field").asText()).append(": ").append(e.path("code").asText()).append(" | "));
        return out.toString();
    }

    /** Dòng bị bỏ qua (kết quả xác nhận SKIP_INVALID) theo ref. */
    static JsonNode skippedRef(JsonNode result, String ref) {
        for (JsonNode r : result.get("skipped")) {
            if (ref.equals(r.path("ref").asText())) {
                return r;
            }
        }
        throw new AssertionError("không có ref " + ref + " trong " + result);
    }

    /** Gắn câu vào nhóm (hoặc Phần) theo khóa. */
    static Map<String, Object> in(String group, Map<String, Object> question) {
        question.put("group", group);
        return question;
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
                "options", List.of(m("id", "A", "text", "y"), m("id", "B", "text", "z")), "reuse", false, "scoring", "PARTIAL"),
                "answerKey", m("matches", m("1", "A"))));
        out.add(m("key", "K6", "type", "ORDER", "prompt", "Sắp xếp", "payload", m("units", List.of(m("id", "u1", "text", "has"), m("id", "u2", "text", "been")),
                "join", "SPACE"), "answerKey", m("accepted", List.of("has been"))));
        out.add(m("key", "K7", "type", "FIX_ERROR", "prompt", "Sửa lỗi", "payload", m("tokens", List.of("I", "goed", "home")),
                "answerKey", m("position", 1, "corrections", List.of("went"))));
        out.add(m("key", "K8", "type", "REWRITE", "prompt", "Viết lại", "payload", m("sentence", "He is tall.", "requiredWord", "very"), "answerKey", m("accepted", List.of("He is very tall."))));
        out.add(m("key", "K9", "type", "WRITING", "prompt", "Viết", "payload", m("task", "Write about your day.", "requiredWords", 50)));
        out.add(m("key", "K10", "type", "SPEAKING", "prompt", "Nói", "payload", m("part", 1, "prompt", "Tell me about your hometown.", "maxSeconds", 30)));
        out.add(m("key", "K11", "type", "PICK_IN_TEXT", "prompt", "Chọn", "payload", m("tokens", List.of("She", "has", "lived", "here"), "select", "WORD",
                "scoring", "PARTIAL"), "answerKey", m("spans", List.of(m("start", 1, "end", 1, "element", "PASSIVE")))));
        return out;
    }
}
