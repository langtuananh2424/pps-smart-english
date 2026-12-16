package com.pps.smartenglish.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-02, FR-ADM-05: PATCH /api/admin/cms/media/{id} đổi tên hiển thị: quyền, kiểm tra tên, 404, nhật ký tên cũ và mới. */
class MediaRenameApiTest extends ApiTestBase {

    private Account student() throws Exception {
        var u = register(newEmail(), "Password123!");
        return login(u.email(), "Password123!");
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), "Password123!");
    }

    private long media(Account owner, String name) {
        var cols = new java.util.HashMap<String, Object>(Map.of("kind", "IMAGE", "status", "READY", "storage_key", "k-" + UUID.randomUUID(),
                "uploaded_by", owner.id(), "mime", "image/webp", "size_bytes", 10L));
        if (name != null) {
            cols.put("original_name", name);
        }
        return new SimpleJdbcInsert(jdbc).withTableName("media_assets").usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private ResultActions patch(Account a, String id, Object body) throws Exception {
        var req = MockMvcRequestBuilders.patch("/api/admin/cms/media/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        return a == null ? mvc.perform(req) : send(req, a.accessToken());
    }

    @Test
    void renamesTrimsAndWritesAuditWithOldAndNewName() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "cu.png");
        patch(ed, "" + id, Map.of("name", "  Ảnh bìa  ")).andExpect(status().isOk()).andExpect(jsonPath("$.originalName").value("Ảnh bìa"))
                .andExpect(jsonPath("$.code").value("M" + id));
        assertEquals("Ảnh bìa", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, id));
        var row = jdbc.queryForMap("select actor_id, action, before_value::text b, after_value::text a from audit_logs"
                + " where target_type = 'MEDIA' and target_id = ?", String.valueOf(id));
        assertEquals(ed.id(), ((Number) row.get("actor_id")).longValue());
        assertEquals("UPDATE", row.get("action"));
        assertEquals(true, row.get("b").toString().contains("cu.png"));
        assertEquals(true, row.get("a").toString().contains("Ảnh bìa"));
    }

    @Test
    void namelessRowCanBeNamed() throws Exception {
        var ed = withRole("ADMIN");
        long id = media(ed, null);
        patch(ed, "" + id, Map.of("name", "Mới")).andExpect(status().isOk()).andExpect(jsonPath("$.originalName").value("Mới"));
    }

    @Test
    void rejectsBlankTooLongAndControlNames() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "giu.png");
        patch(ed, "" + id, Map.of("name", "   ")).andExpect(status().isBadRequest());
        patch(ed, "" + id, Map.of("name", "x".repeat(201))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.name").exists());
        patch(ed, "" + id, Map.of("name", "a\u0007b")).andExpect(status().isBadRequest());
        patch(ed, "" + id, Map.of()).andExpect(status().isBadRequest());
        patch(ed, "" + id, Map.of("name", "x".repeat(200))).andExpect(status().isOk());
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'MEDIA' and target_id = ?", String.valueOf(id)));
    }

    @Test
    void unknownIdIs404AndNonStaffIs403() throws Exception {
        var ed = withRole("EDITOR");
        patch(ed, "999999999", Map.of("name", "x")).andExpect(status().isNotFound());
        patch(ed, "abc", Map.of("name", "x")).andExpect(status().isNotFound());
        long id = media(ed, "a.png");
        patch(student(), "" + id, Map.of("name", "hack")).andExpect(status().isForbidden());
        patch(null, "" + id, Map.of("name", "hack")).andExpect(status().isUnauthorized());
        assertEquals("a.png", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, id));
    }
}
