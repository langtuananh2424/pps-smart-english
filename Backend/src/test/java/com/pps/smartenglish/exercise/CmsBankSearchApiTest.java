package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-02: GET /api/admin/cms/banks (tìm bộ toàn CMS): quyền, lọc, thoát % và _, phân trang con trỏ, trần limit. */
class CmsBankSearchApiTest extends ApiTestBase {

    private static final String URL = "/api/admin/cms/banks";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(pg(cols)).longValue();
    }

    private Account student() throws Exception {
        var u = register(newEmail(), "Password123!");
        return login(u.email(), "Password123!");
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), "Password123!");
    }

    private record Tree(long course, long topic) {}

    private Tree tree(String courseTitle) {
        long c = insert("courses", Map.of("slug", "bs-" + UUID.randomUUID(), "title", courseTitle, "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Unit 1", "sort_order", 1, "is_free_trial", false, "status", "PUBLISHED"));
        return new Tree(c, t);
    }

    private long bank(long topic, String title, String status) {
        return insert("question_banks", Map.of("topic_id", topic, "title", title, "is_trial", false, "status", status));
    }

    private JsonNode get(Account a, String query) throws Exception {
        var res = send(MockMvcRequestBuilders.get(java.net.URI.create(URL + query)), a.accessToken()).andExpect(status().isOk()).andReturn();
        return json.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void requiresCmsPermission() throws Exception {
        send(MockMvcRequestBuilders.get(java.net.URI.create(URL)), student().accessToken()).andExpect(status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.get(java.net.URI.create(URL))).andExpect(status().isUnauthorized());
        get(withRole("EDITOR"), "");
    }

    @Test
    void filtersByNameCourseTopicAndStatusAndReturnsContext() throws Exception {
        var ed = withRole("EDITOR");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        var a = tree("Khóa A " + tag);
        var b = tree("Khóa B " + tag);
        long b1 = bank(a.topic(), "Grammar " + tag, "PUBLISHED");
        bank(a.topic(), "Reading " + tag, "DRAFT");
        bank(b.topic(), "grammar B " + tag, "DRAFT");
        question(b1);

        var byName = get(ed, "?q=" + ("  GRAMMAR " + tag + " ").replace(" ", "%20"));
        assertEquals(1, byName.get("data").size());
        var item = byName.get("data").get(0);
        assertEquals(b1, item.get("id").asLong());
        assertEquals(1, item.get("questionCount").asLong());
        assertEquals(a.course(), item.get("courseId").asLong());
        assertEquals("Khóa A " + tag, item.get("courseTitle").asText());
        assertEquals(a.topic(), item.get("topicId").asLong());
        assertEquals("Unit 1", item.get("topicTitle").asText());
        assertEquals("PUBLISHED", item.get("status").asText());
        assertEquals("PRACTICE", item.get("mode").asText());
        assertFalse(item.get("updatedAt").isNull());

        assertEquals(2, get(ed, "?courseId=" + a.course()).get("data").size());
        assertEquals(1, get(ed, "?topicId=" + b.topic()).get("data").size());
        assertEquals(1, get(ed, "?courseId=" + a.course() + "&status=DRAFT").get("data").size());
        send(MockMvcRequestBuilders.get(java.net.URI.create(URL + "?status=BOGUS")), ed.accessToken()).andExpect(status().isBadRequest());
    }

    @Test
    void excludesBanksWithoutTopic() throws Exception {
        var ed = withRole("EDITOR");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        // DRAFT: chỉ được một đề đầu vào PUBLISHED toàn hệ thống, test khác chạy trước có thể đã xuất bản một đề.
        insert("question_banks", Map.of("title", "Placement " + tag, "is_trial", false, "status", "DRAFT", "purpose", "PLACEMENT",
                "mode", "EXAM", "time_limit_sec", 600));
        assertEquals(0, get(ed, "?q=" + tag).get("data").size());
    }

    @Test
    void escapesLikeWildcardsAndRejectsLongQuery() throws Exception {
        var ed = withRole("EDITOR");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        var t = tree("Khóa " + tag);
        bank(t.topic(), "100% " + tag, "DRAFT");
        bank(t.topic(), "100x " + tag, "DRAFT");
        bank(t.topic(), "a_b " + tag, "DRAFT");
        bank(t.topic(), "axb " + tag, "DRAFT");
        assertEquals(1, get(ed, "?courseId=" + t.course() + "&q=100%25").get("data").size());
        assertEquals(1, get(ed, "?courseId=" + t.course() + "&q=a_b").get("data").size());
        assertEquals(1, get(ed, "?courseId=" + t.course() + "&q=%25").get("data").size());
        send(MockMvcRequestBuilders.get(java.net.URI.create(URL + "?q=" + "x".repeat(101))), ed.accessToken()).andExpect(status().isBadRequest());
    }

    @Test
    void paginatesStablyAndCapsLimit() throws Exception {
        var ed = withRole("EDITOR");
        var t = tree("Khóa trang " + UUID.randomUUID());
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 105; i++) {
            ids.add(bank(t.topic(), "Bộ " + i, "DRAFT"));
        }
        var seen = new ArrayList<Long>();
        String cursor = null;
        int pages = 0;
        do {
            var page = get(ed, "?courseId=" + t.course() + "&limit=20" + (cursor == null ? "" : "&cursor=" + cursor));
            assertTrue(page.get("data").size() <= 20);
            page.get("data").forEach(n -> seen.add(n.get("id").asLong()));
            cursor = page.get("nextCursor").isNull() ? null : page.get("nextCursor").asText();
            pages++;
        } while (cursor != null);
        assertEquals(6, pages);
        var expected = new ArrayList<>(ids);
        java.util.Collections.reverse(expected);
        assertEquals(expected, seen);

        assertEquals(100, get(ed, "?courseId=" + t.course() + "&limit=500").get("data").size());
        assertEquals(20, get(ed, "?courseId=" + t.course()).get("data").size());
        send(MockMvcRequestBuilders.get(java.net.URI.create(URL + "?limit=0")), ed.accessToken()).andExpect(status().isBadRequest());
        send(MockMvcRequestBuilders.get(java.net.URI.create(URL + "?cursor=%25%25")), ed.accessToken()).andExpect(status().isBadRequest());
    }

    @Test
    void pagesByNumberWithTotalAndFiltersModeAndTrial() throws Exception {
        var ed = withRole("EDITOR");
        var t = tree("Khóa số trang " + UUID.randomUUID());
        var ids = new ArrayList<Long>();
        for (int i = 0; i < 5; i++) {
            ids.add(bank(t.topic(), "Bộ " + i, "DRAFT"));
        }
        jdbc.update("update question_banks set is_trial = true where id in (?, ?)", ids.get(0), ids.get(1));
        jdbc.update("update question_banks set mode = 'EXAM', time_limit_sec = 600 where id = ?", ids.get(4));
        String base = "?courseId=" + t.course() + "&page=";

        var p2 = get(ed, base + "2&limit=2");
        assertEquals(5, p2.get("total").asInt());
        assertEquals(ids.get(2), p2.get("data").get(0).get("id").asLong());
        assertEquals(1, get(ed, base + "3&limit=2").get("data").size());
        assertEquals(4, get(ed, base + "1&mode=PRACTICE").get("total").asInt());
        assertEquals(2, get(ed, base + "1&trial=true").get("total").asInt());
        assertEquals(0, get(ed, base + "1&trial=true&mode=EXAM").get("total").asInt());
        for (String bad : List.of("?mode=BOGUS", "?page=0", "?trial=abc")) {
            send(MockMvcRequestBuilders.get(java.net.URI.create(URL + bad)), ed.accessToken()).andExpect(status().isBadRequest());
        }
    }

    private void question(long bank) {
        jdbc.update("insert into questions (bank_id, type, prompt, payload, answer_key, sort_order) values (?, 'CHOICE_ONE', 'p',"
                + " cast('{}' as jsonb), cast('{}' as jsonb), 1)", bank);
        jdbc.update("insert into questions (bank_id, type, prompt, payload, answer_key, sort_order, archived_at) values (?, 'CHOICE_ONE', 'old',"
                + " cast('{}' as jsonb), cast('{}' as jsonb), 2, now())", bank);
    }
}
