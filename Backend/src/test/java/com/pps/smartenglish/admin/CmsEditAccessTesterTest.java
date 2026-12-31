package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester #301 mục 5: đổi thứ tự khóa rồi mới đọc không được đổi quyền, mã lỗi, hay cho người không có quyền giữ khóa bộ. */
class CmsEditAccessTesterTest extends ApiTestBase {

    @Autowired TransactionTemplate tx;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private record Rows(long bank, List<String[]> urls) {}

    /** Đề thi (mode EXAM): chỉ cms.manage thấy. Mỗi dòng: url, mã lỗi khi không thấy. */
    private Rows examRows() {
        long c = insert("courses", Map.of("slug", "ce-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long b = insert("question_banks", Map.of("topic_id", t, "title", "Đề thi", "is_trial", false, "status", "PUBLISHED", "mode", "EXAM"));
        long g = insert("question_groups", Map.of("bank_id", b, "sort_order", 1, "title", "gốc"));
        long q = jdbc.queryForObject("insert into questions (bank_id, type, prompt, payload, answer_key, sort_order) values (?, 'CHOICE_ONE', 'gốc', '{}', '{}', 1) returning id",
                Long.class, b);
        long h = insert("question_hints", Map.of("question_id", q, "content", "gốc", "sort_order", 1));
        long f = insert("bank_faqs", Map.of("bank_id", b, "question", "gốc", "answer", "gốc", "sort_order", 1));
        return new Rows(b, List.of(new String[] {"/questions/" + q, "question_not_found"}, new String[] {"/groups/" + g, "group_not_found"},
                new String[] {"/hints/" + h, "hint_not_found"}, new String[] {"/faqs/" + f, "faq_not_found"}));
    }

    private Account withPermission(String code) throws Exception {
        var u = register(newEmail(), "Password123!");
        if (code != null) {
            jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) select ?, id, 'GRANT' from permissions where code = ?", u.id(), code);
        }
        return login(u.email(), "Password123!");
    }

    private String call(HttpMethod method, String url, Account who) throws Exception {
        var req = request(method, "/api/admin/cms" + url).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"hack\",\"prompt\":\"hack\",\"content\":\"hack\",\"question\":\"hack\"}");
        var res = send(req, who.accessToken()).andReturn().getResponse();
        String body = res.getContentAsString();
        return res.getStatus() + " " + (body.isEmpty() ? "" : json.readTree(body).at("/error/code").asText());
    }

    @Test
    void contentEditorCannotTouchExamRowsAndLearnsNothing() throws Exception {
        var rows = examRows();
        var editor = withPermission("cms.content");
        for (var r : rows.urls()) {
            for (var m : List.of(HttpMethod.PATCH, HttpMethod.DELETE)) {
                assertEquals("404 " + r[1], call(m, r[0], editor), m + r[0]);
                String missing = r[0].replaceAll("\\d+$", "999999999");
                assertEquals("404 " + r[1], call(m, missing, editor), "bản ghi không tồn tại phải trả y hệt: " + m + missing);
            }
        }
        assertEquals(1, count("select count(*) from question_banks b join questions q on q.bank_id = b.id join question_groups g on g.bank_id = b.id "
                + "join question_hints h on h.question_id = q.id join bank_faqs f on f.bank_id = b.id where b.id = ? and q.prompt = 'gốc' and g.title = 'gốc' "
                + "and h.content = 'gốc' and f.question = 'gốc'", rows.bank()));
        // khóa bộ được nhả ngay sau khi bị từ chối
        tx.executeWithoutResult(t -> jdbc.queryForList("select id from question_banks where id = ? for update nowait", rows.bank()));
    }

    /** Học viên bị chặn ở tầng phân quyền trước khi tới câu khóa: 403 ngay cả khi có người đang giữ khóa bộ. */
    @Test
    void studentIsRefusedBeforeReachingTheBankLock() throws Exception {
        var rows = examRows();
        var student = withPermission(null);
        tx.executeWithoutResult(t -> {
            jdbc.queryForList("select id from question_banks where id = ? for update", rows.bank());
            for (var r : rows.urls()) {
                String got = CompletableFuture.supplyAsync(() -> {
                    try {
                        return call(HttpMethod.PATCH, r[0], student);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }).orTimeout(10, TimeUnit.SECONDS).join();
                assertEquals("403", got.substring(0, 3), r[0]);
            }
        });
    }
}
