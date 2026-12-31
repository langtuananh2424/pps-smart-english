package com.pps.smartenglish.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Bản gộp của isStaff (bảo mật FR-CLS-08): tài khoản nhân sự không được lọt thành học viên. */
class StaffAmongTest extends ApiTestBase {

    @Autowired PermissionService permissions;

    private long user(String... roles) throws Exception {
        long id = register(newEmail(), "mat-khau-1").id();
        jdbc.update("delete from user_roles where user_id = ?", id);
        for (String role : roles) {
            jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", id, role);
        }
        return id;
    }

    /** expiry: null = không hết hạn; '1 day' hoặc '-1 day' so với hiện tại. */
    private void override(long user, String permission, String effect, String expiry) {
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect, expires_at) "
                + "select ?, id, ?, CURRENT_TIMESTAMP + cast(? as interval) from permissions where code = ?", user, effect, expiry, permission);
    }

    @Test
    void matchesExpectedForEveryCaseAloneAndInBulk() throws Exception {
        var expected = new LinkedHashMap<Long, Boolean>();
        expected.put(user(), false);
        expected.put(user("STUDENT"), false);
        expected.put(user("TEACHER"), true);
        expected.put(user("STUDENT", "ASSISTANT"), true);

        for (var c : new Object[][] {{null, true}, {"1 day", true}, {"-1 day", false}}) {
            long u = user("STUDENT");
            override(u, "student.view", "GRANT", (String) c[0]);
            expected.put(u, (Boolean) c[1]);
        }
        long learnOnly = user("STUDENT");
        override(learnOnly, "learn.access", "REVOKE", null);
        expected.put(learnOnly, false);
        // role nhân sự vẫn là nhân sự dù mọi quyền của role bị chặn riêng
        long revoked = user("TEACHER");
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) select ?, rp.permission_id, 'REVOKE' "
                + "from role_permissions rp join roles r on r.id = rp.role_id where r.code = 'TEACHER'", revoked);
        expected.put(revoked, true);

        assertEquals(expected.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).collect(Collectors.toSet()),
                permissions.staffAmong(expected.keySet()));
        expected.forEach((id, staff) -> assertEquals(staff, permissions.isStaff(id), "user " + id));
        assertEquals(Set.of(), permissions.staffAmong(Set.of()));
    }
}
