package com.pps.smartenglish.provision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Tester #303, FR-CLS-08: một lô trộn mọi trạng thái đăng ký và mọi kiểu nhân sự. Bước kiểm (gộp) phải cho từng người đúng kết quả
 * của mình và trùng với bước ghi (xử lý từng người một).
 */
class ProvisionPreviewTesterTest extends ProvisionTestBase {

    private void enroll(long user, long course, String status, String expires, boolean direct) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at, direct) values (?, ?, ?, now() - interval '400 days', now() + cast(? as interval), ?)",
                user, course, status, expires, direct);
    }

    private void override(long user, String permission, String effect, String expiry) {
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect, expires_at) "
                + "select ?, id, ?, now() + cast(? as interval) from permissions where code = ?", user, effect, expiry, permission);
    }

    @Test
    void everyRowGetsItsOwnOutcomeAndConfirmAgrees() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("SELF_PACED");
        long other = course("SELF_PACED");
        var expected = new LinkedHashMap<Long, String>(); // user -> access, hoặc mã lỗi
        var rows = new ArrayList<Map<String, Object>>();
        String[] kinds = {"none", "expired", "near", "far", "unlimited", "bonusOnly", "otherCourse", "statusExpired",
                "granted", "grantLapsed", "learnRevoked", "teacherAllRevoked", "locked", "farAndRoleless"};
        for (String kind : kinds) {
            var u = kind.startsWith("teacher") ? withRole("TEACHER") : register(newEmail(), PASSWORD);
            String want = "CREATED";
            switch (kind) {
                case "expired" -> { enroll(u.id(), course, "ACTIVE", "-1 day", true); want = "EXTENDED"; }
                case "near" -> { enroll(u.id(), course, "ACTIVE", "10 days", true); want = "EXTENDED"; }
                case "far" -> { enroll(u.id(), course, "ACTIVE", "900 days", true); want = "UNCHANGED"; }
                case "unlimited" -> { enroll(u.id(), course, "ACTIVE", null, true); want = "UNCHANGED"; }
                case "bonusOnly" -> { enroll(u.id(), course, "ACTIVE", null, false); want = "EXTENDED"; }
                case "otherCourse" -> enroll(u.id(), other, "ACTIVE", null, true);
                case "statusExpired" -> { enroll(u.id(), course, "EXPIRED", "900 days", true); want = "EXTENDED"; }
                case "granted" -> { override(u.id(), "student.view", "GRANT", "1 day"); want = "row_staff_account"; }
                case "grantLapsed" -> override(u.id(), "student.view", "GRANT", "-1 day");
                case "learnRevoked" -> override(u.id(), "learn.access", "REVOKE", null);
                case "teacherAllRevoked" -> {
                    jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) select ?, id, 'REVOKE' from permissions", u.id());
                    want = "row_staff_account";
                }
                case "locked" -> { jdbc.update("update users set status = 'LOCKED' where id = ?", u.id()); want = "account_is_locked"; }
                case "farAndRoleless" -> {
                    jdbc.update("delete from user_roles where user_id = ?", u.id());
                    enroll(u.id(), course, "ACTIVE", "900 days", true);
                    want = "UNCHANGED";
                }
                default -> { }
            }
            expected.put(u.id(), want);
            rows.add(row(rows.size() + 1, u.email(), "Tên", null));
        }
        rows.add(row(rows.size() + 1, newEmail(), "Người mới", null));
        var batch = batch(course, null, "TEMP_PASSWORD", "SKIP_INVALID", rows);
        var checked = body(postJson(BASE + "/check", batch, admin.accessToken()).andExpect(status().isOk()));
        var written = confirm(batch, admin.accessToken());
        var want = new ArrayList<>(expected.values());
        want.add("CREATED");
        assertEquals(want, outcomes(checked));
        assertEquals(want, outcomes(written));
        // người bị từ chối không được cấp gì
        int i = 0;
        for (var e : expected.entrySet()) {
            int got = count("select count(*) from user_course_enrollments where user_id = ? and course_id = ?", e.getKey(), course);
            assertEquals(e.getValue().contains("_") ? 0 : 1, got, kinds[i++]);
        }
        assertNull(checked.get("rows").get(0).get("tempPassword").textValue());
        // không còn gì để kiểm: danh sách tài khoản có sẵn rỗng
        var fresh = body(postJson(BASE + "/check", batch(course, null, "TEMP_PASSWORD", "SKIP_INVALID", List.of(row(1, newEmail(), "Mới", null))), admin.accessToken()).andExpect(status().isOk()));
        assertEquals(List.of("CREATED"), outcomes(fresh));
    }

    private static List<String> outcomes(JsonNode result) {
        var out = new ArrayList<String>();
        result.get("rows").forEach(r -> out.add(r.hasNonNull("errorCode") ? r.get("errorCode").asText() : r.get("access").asText()));
        return out;
    }
}
