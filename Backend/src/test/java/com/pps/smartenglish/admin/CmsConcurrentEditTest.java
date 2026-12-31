package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.LockRace;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-ADM-02: hai người soạn sửa cùng lúc, người chờ khóa bộ không được ghi đè bằng bản đọc trước khi chờ. */
class CmsConcurrentEditTest extends ApiTestBase {

    private static final String CMS = "/api/admin/cms";

    @Autowired TransactionTemplate tx;

    private String token;
    private long bank;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private org.springframework.test.web.servlet.ResultActions call(HttpMethod method, String url, Object body) throws Exception {
        var req = request(method, CMS + url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, token);
    }

    private long create(String url, Object body) throws Exception {
        var res = call(HttpMethod.POST, url, body).andReturn().getResponse();
        assertEquals(201, res.getStatus(), res.getContentAsString());
        return json.readTree(res.getContentAsString()).get("id").asLong();
    }

    private void setUp() throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        token = login(u.email(), "Password123!").accessToken();
        long c = insert("courses", Map.of("slug", "cc-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        bank = create("/topics/" + t + "/banks", Map.of("title", "Bộ", "isTrial", false));
    }

    private long question() throws Exception {
        return create("/banks/" + bank + "/questions", Map.of("type", "GAP_FILL", "prompt", "Đề",
                "payload", Map.of("text", "I like {b1}.", "gaps", List.of(Map.of("id", "b1", "mode", "TYPE"))),
                "answerKey", Map.of("gaps", Map.of("b1", Map.of("accepted", List.of("tea"))))));
    }

    /** Sửa A giữ khóa (chưa commit), sửa B chạy song song; trả mã HTTP của B. */
    private int race(HttpMethod firstMethod, String url, Object first, HttpMethod secondMethod, Object second) throws Exception {
        return LockRace.run(tx, jdbc, () -> {
            var res = call(firstMethod, url, first).andReturn().getResponse();
            assertEquals(true, res.getStatus() < 300, res.getContentAsString());
            return null;
        }, () -> call(secondMethod, url, second).andReturn().getResponse().getStatus());
    }

    private String column(String table, String column, long id) {
        return jdbc.queryForObject("select " + column + "::text from " + table + " where id = ?", String.class, id);
    }

    @Test
    void questionKeepsBothAnswerAndExplanationEdits() throws Exception {
        setUp();
        long q = question();
        assertEquals(200, race(HttpMethod.PATCH, "/questions/" + q,
                Map.of("answerKey", Map.of("gaps", Map.of("b1", Map.of("accepted", List.of("coffee"))))),
                HttpMethod.PATCH, Map.of("explanation", "Giải thích mới")));
        assertEquals("Giải thích mới", column("questions", "explanation", q));
        assertEquals(true, column("questions", "answer_key", q).contains("coffee"));
        assertEquals("2", column("questions", "answer_version", q));
    }

    @Test
    void groupKeepsBothEdits() throws Exception {
        setUp();
        long g = create("/banks/" + bank + "/groups", Map.of("title", "cũ"));
        assertEquals(200, race(HttpMethod.PATCH, "/groups/" + g, Map.of("title", "mới"), HttpMethod.PATCH, Map.of("instruction", "đọc kỹ")));
        assertEquals("mới", column("question_groups", "title", g));
        assertEquals("đọc kỹ", column("question_groups", "instruction", g));
    }

    @Test
    void hintKeepsBothEdits() throws Exception {
        setUp();
        long h = create("/questions/" + question() + "/hints", Map.of("content", "cũ"));
        assertEquals(200, race(HttpMethod.PATCH, "/hints/" + h, Map.of("content", "mới"), HttpMethod.PATCH, Map.of("detail", "chi tiết")));
        assertEquals("mới", column("question_hints", "content", h));
        assertEquals("chi tiết", column("question_hints", "detail", h));
    }

    @Test
    void faqKeepsBothEdits() throws Exception {
        setUp();
        long f = create("/banks/" + bank + "/faqs", Map.of("question", "cũ", "answer", "cũ"));
        assertEquals(200, race(HttpMethod.PATCH, "/faqs/" + f, Map.of("question", "mới"), HttpMethod.PATCH, Map.of("answer", "trả lời")));
        assertEquals("mới", column("bank_faqs", "question", f));
        assertEquals("trả lời", column("bank_faqs", "answer", f));
    }

    @Test
    void editRacingDeleteGets404() throws Exception {
        setUp();
        long q = question();
        assertEquals(404, race(HttpMethod.DELETE, "/questions/" + q, null, HttpMethod.PATCH, Map.of("explanation", "x")));
        long g = create("/banks/" + bank + "/groups", Map.of("title", "cũ"));
        assertEquals(404, race(HttpMethod.DELETE, "/groups/" + g, null, HttpMethod.PATCH, Map.of("title", "x")));
        long h = create("/questions/" + question() + "/hints", Map.of("content", "cũ"));
        assertEquals(404, race(HttpMethod.DELETE, "/hints/" + h, null, HttpMethod.PATCH, Map.of("content", "x")));
        long f = create("/banks/" + bank + "/faqs", Map.of("question", "cũ", "answer", "cũ"));
        assertEquals(404, race(HttpMethod.DELETE, "/faqs/" + f, null, HttpMethod.PATCH, Map.of("answer", "x")));
    }
}
