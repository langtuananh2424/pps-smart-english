package com.pps.smartenglish.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester (issue #161): PATCH /api/admin/cms/media/{id}: biên tên (unicode, ký tự vô hình), mass assignment, vai thiếu quyền, body lớn. */
class MediaRenameTesterTest extends ApiTestBase {

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), "Password123!");
    }

    private long media(Account owner, String status) {
        var cols = new HashMap<String, Object>(Map.of("kind", "IMAGE", "status", status, "storage_key", "k-" + UUID.randomUUID(),
                "uploaded_by", owner.id(), "mime", "image/webp", "size_bytes", 10L, "original_name", "goc.png"));
        return new SimpleJdbcInsert(jdbc).withTableName("media_assets").usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private ResultActions patch(Account a, long id, String rawJson) throws Exception {
        return send(MockMvcRequestBuilders.patch("/api/admin/cms/media/" + id).contentType(MediaType.APPLICATION_JSON).content(rawJson),
                a.accessToken());
    }

    @Test
    void twoHundredEmojiAreAcceptedAnd201Rejected() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "READY");
        patch(ed, id, json.writeValueAsString(Map.of("name", "😀".repeat(200)))).andExpect(status().isOk());
        patch(ed, id, json.writeValueAsString(Map.of("name", "😀".repeat(201)))).andExpect(status().isBadRequest());
    }

    @Test
    void invisibleFormatCharsAndNewlinesAreRejected() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "READY");
        for (String bad : new String[] {"a‮gnp.exe", "a​b", "a\nb", "a\tb", "a\u0000b"}) {
            patch(ed, id, json.writeValueAsString(Map.of("name", bad))).andExpect(status().isBadRequest());
        }
        assertEquals("goc.png", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, id));
    }

    @Test
    void extraFieldsInBodyDoNotChangeOtherColumns() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "READY");
        patch(ed, id, "{\"name\":\"moi\",\"storageKey\":\"../../etc/passwd\",\"status\":\"PENDING\",\"uploadedBy\":1,\"kind\":\"VIDEO\"}")
                .andExpect(status().isOk());
        var row = jdbc.queryForMap("select status, kind, storage_key, uploaded_by from media_assets where id = ?", id);
        assertEquals("READY", row.get("status"));
        assertEquals("IMAGE", row.get("kind"));
        assertEquals(ed.id(), ((Number) row.get("uploaded_by")).longValue());
        assertEquals(false, row.get("storage_key").toString().contains("passwd"));
    }

    @Test
    void oversizedBodyIsRejectedWithoutTouchingRow() throws Exception {
        var ed = withRole("EDITOR");
        long id = media(ed, "READY");
        patch(ed, id, json.writeValueAsString(Map.of("name", "x".repeat(1001)))).andExpect(status().isBadRequest());
        assertEquals("goc.png", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, id));
    }

    @Test
    void staffWithoutCmsContentIs403() throws Exception {
        long id = media(withRole("EDITOR"), "READY");
        for (String role : new String[] {"TEACHER", "SUPPORT", "ACCOUNTANT", "ASSISTANT"}) {
            patch(withRole(role), id, "{\"name\":\"hack\"}").andExpect(status().isForbidden());
        }
        assertEquals("goc.png", jdbc.queryForObject("select original_name from media_assets where id = ?", String.class, id));
    }

    @Test
    void pendingUploadIsNotRenamable() throws Exception {
        // Thư viện chỉ liệt kê bản READY; đổi tên bản PENDING (upload dở của người khác) không có lối vào hợp lệ từ giao diện.
        var ed = withRole("EDITOR");
        long id = media(ed, "PENDING");
        patch(ed, id, "{\"name\":\"x\"}").andExpect(status().isNotFound());
    }
}
