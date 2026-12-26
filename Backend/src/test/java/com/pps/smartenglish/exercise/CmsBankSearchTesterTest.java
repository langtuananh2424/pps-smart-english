package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester (issue #161): tìm bộ toàn CMS: thoát '!', chèn SQL, chữ hoa tiếng Việt, tham số sai kiểu, vai không có cms.content. */
class CmsBankSearchTesterTest extends ApiTestBase {

    private static final String URL = "/api/admin/cms/banks";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(pg(cols)).longValue();
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), "Password123!");
    }

    private long course(String title) {
        long c = insert("courses", Map.of("slug", "bst-" + UUID.randomUUID(), "title", title, "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit 1", "sort_order", 1, "is_free_trial", false, "status", "PUBLISHED"));
        return t * 1_000_000_000L + c; // gói topic và course vào một số để trả về gọn
    }

    private long bank(long packed, String title) {
        return insert("question_banks", Map.of("topic_id", packed / 1_000_000_000L, "title", title, "is_trial", false, "status", "DRAFT"));
    }

    private String q(long packed, String text) {
        return "?courseId=" + (packed % 1_000_000_000L) + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private JsonNode get(Account a, String query) throws Exception {
        var res = send(MockMvcRequestBuilders.get(URI.create(URL + query)), a.accessToken()).andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void exclamationInQueryMatchesLiterallyNotAsEscape() throws Exception {
        var ed = withRole("EDITOR");
        long c = course("Khóa " + UUID.randomUUID());
        bank(c, "Wow! 1");
        bank(c, "Wow 1");
        bank(c, "a!%b");
        bank(c, "a!xb");
        assertEquals(1, get(ed, q(c, "wow!")).get("data").size());
        assertEquals(3, get(ed, q(c, "!")).get("data").size());
        assertEquals(1, get(ed, q(c, "a!%b")).get("data").size());
        assertEquals(0, get(ed, q(c, "!!")).get("data").size());
    }

    @Test
    void sqlInjectionInQueryIsTreatedAsText() throws Exception {
        var ed = withRole("EDITOR");
        long c = course("Khóa " + UUID.randomUUID());
        bank(c, "Normal");
        for (String evil : new String[] {"' or 1=1 --", "%' or '1'='1", "'); drop table question_banks; --", "\\", "\\%"}) {
            assertEquals(0, get(ed, q(c, evil)).get("data").size(), evil);
        }
        assertEquals(1, get(ed, q(c, "nor mal".replace(" ", ""))).get("data").size()); // đối chứng: mã hóa URL đúng
        assertEquals(1, count("select count(*) from question_banks where title = 'Normal' and topic_id = ?", c / 1_000_000_000L));
    }

    @Test
    void vietnameseUppercaseTitleMatchesLowercaseQuery() throws Exception {
        var ed = withRole("EDITOR");
        long c = course("Khóa " + UUID.randomUUID());
        bank(c, "ĐỀ ÔN TẬP NGỮ PHÁP");
        assertEquals(1, get(ed, q(c, "đề ôn")).get("data").size());
        assertEquals(1, get(ed, q(c, "Đề Ôn")).get("data").size());
    }

    @Test
    void wrongTypedParamsAre400NotServerError() throws Exception {
        var ed = withRole("EDITOR");
        for (String bad : new String[] {"?courseId=abc", "?topicId=1%20or%201=1", "?status=draft'--", "?limit=abc",
                "?cursor=" + java.util.Base64.getUrlEncoder().encodeToString("1 or 1=1".getBytes(StandardCharsets.UTF_8))}) {
            int code = send(MockMvcRequestBuilders.get(URI.create(URL + bad)), ed.accessToken()).andReturn().getResponse().getStatus();
            assertEquals(400, code, bad);
        }
    }

    @Test
    void lowercaseStatusIsRejectedOrNormalised() throws Exception {
        var ed = withRole("EDITOR");
        int code = send(MockMvcRequestBuilders.get(URI.create(URL + "?status=draft")), ed.accessToken()).andReturn().getResponse().getStatus();
        assertTrue(code == 400 || code == 200);
    }

    @Test
    void staffWithoutCmsContentIs403() throws Exception {
        for (String role : new String[] {"TEACHER", "SUPPORT", "ACCOUNTANT", "ASSISTANT", "TRAINING_MANAGER", "DIRECTOR"}) {
            if (count("select count(*) from roles where code = ?", role) == 0) {
                continue;
            }
            var a = withRole(role);
            boolean hasCms = count("select count(*) from role_permissions rp join roles r on r.id = rp.role_id join permissions p"
                    + " on p.id = rp.permission_id where r.code = ? and p.code = 'cms.content'", role) > 0;
            int code = send(MockMvcRequestBuilders.get(URI.create(URL)), a.accessToken()).andReturn().getResponse().getStatus();
            assertEquals(hasCms ? 200 : 403, code, role);
        }
    }
}
