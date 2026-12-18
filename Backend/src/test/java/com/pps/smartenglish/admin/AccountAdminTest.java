package com.pps.smartenglish.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.auth.service.IdentityTokenVerifier;
import com.pps.smartenglish.auth.service.IdentityTokenVerifier.ExternalIdentity;
import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-07, D-184: khóa/mở khóa tài khoản. */
class AccountAdminTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    @MockitoBean IdentityTokenVerifier verifier;
    private List<Long> locked = List.of();

    @BeforeEach
    void init() {
        locked = List.of();
        when(verifier.provider()).thenReturn("GOOGLE");
    }

    @AfterEach
    void restore() {
        locked.forEach(id -> jdbc.update("update users set status = 'ACTIVE' where id = ?", id));
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions lock(Account by, long id, String reason) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/admin/users/" + id + "/lock").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reason", reason))), by.accessToken());
    }

    private ResultActions unlock(Account by, long id) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/admin/users/" + id + "/unlock"), by.accessToken());
    }

    private ResultActions list(Account by, String query) throws Exception {
        return send(get("/api/admin/accounts" + query), by.accessToken());
    }

    private String statusOf(long id) {
        return jdbc.queryForObject("select status from users where id = ?", String.class, id);
    }

    @Test
    void kindSplitsStaffAndStudents() throws Exception {
        var admin = withRole("ADMIN");
        var teacher = withRole("TEACHER"); // có cả vai trò học viên lẫn giáo viên: là nhân sự
        var student = register(newEmail(), PASSWORD);
        for (var c : List.of(List.of(teacher, "STAFF", 1), List.of(teacher, "STUDENT", 0), List.of(student, "STAFF", 0), List.of(student, "STUDENT", 1))) {
            list(admin, "?page=1&q=" + ((Account) c.get(0)).email() + "&kind=" + c.get(1)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(c.get(2))).andExpect(jsonPath("$.total").value(c.get(2)));
        }
        list(admin, "?kind=abc").andExpect(status().isBadRequest());
    }

    @Test
    void onlyUserLockPermissionHolderMayUse() throws Exception {
        var target = register(newEmail(), PASSWORD);
        for (Account a : List.of(withRole("SUPPORT"), withRole("TEACHER"), register(newEmail(), PASSWORD))) {
            list(a, "").andExpect(status().isForbidden());
            lock(a, target.id(), "x").andExpect(status().isForbidden());
            unlock(a, target.id()).andExpect(status().isForbidden());
        }
        assertThat(statusOf(target.id())).isEqualTo("ACTIVE");
        assertThat(count("select count(*) from role_permissions rp join roles r on r.id = rp.role_id join permissions p on p.id = rp.permission_id "
                + "where p.code = 'user.lock' and r.code <> 'ADMIN'")).isZero();
    }

    @Test
    void lockRevokesSessionsBlocksPasswordLoginAndUnlockRestores() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        lock(admin, s.id(), "  Vi phạm điều khoản  ").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));

        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", s.id())).isZero();
        post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", s.refreshToken())).andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", s.email(), "password", PASSWORD), newIp()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_locked"));
        assertThat(count("select count(*) from audit_logs where action = 'LOCK' and target_id = ? and reason = 'Vi phạm điều khoản'",
                String.valueOf(s.id()))).isEqualTo(1);

        unlock(admin, s.id()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        login(s.email(), PASSWORD);
        assertThat(count("select count(*) from audit_logs where action = 'UNLOCK' and target_id = ?", String.valueOf(s.id()))).isEqualTo(1);
    }

    @Test
    void lockBlocksGoogleLogin() throws Exception {
        var admin = withRole("ADMIN");
        when(verifier.verify("tok")).thenReturn(new ExternalIdentity("sub-" + UUID.randomUUID(), newEmail(), "G"));
        var body = Map.of("idToken", "tok", "dateOfBirth", "2000-01-01", "termsAccepted", true);
        long id = json.readTree(post("/api/auth/oauth/google", body, newIp()).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString()).at("/user/id").asLong();
        lock(admin, id, "gian lận").andExpect(status().isOk());
        post("/api/auth/oauth/google", body, newIp()).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("account_locked"));
    }

    @Test
    void lockValidatesReasonAndTarget() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        lock(admin, s.id(), "   ").andExpect(status().isBadRequest());
        lock(admin, s.id(), "x".repeat(501)).andExpect(status().isBadRequest());
        send(MockMvcRequestBuilders.post("/api/admin/users/" + s.id() + "/lock").contentType(MediaType.APPLICATION_JSON).content("{}"), admin.accessToken())
                .andExpect(status().isBadRequest());
        assertThat(statusOf(s.id())).isEqualTo("ACTIVE");
        lock(admin, 999_999_999L, "x").andExpect(status().isNotFound());
        send(MockMvcRequestBuilders.post("/api/admin/users/abc/lock").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"), admin.accessToken())
                .andExpect(status().isNotFound());
    }

    @Test
    void lockAndUnlockAreIdempotentWithOneAuditEntry() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        unlock(admin, s.id()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        lock(admin, s.id(), "a").andExpect(status().isOk());
        lock(admin, s.id(), "b").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));
        assertThat(count("select count(*) from audit_logs where action = 'LOCK' and target_id = ?", String.valueOf(s.id()))).isEqualTo(1);
        assertThat(count("select count(*) from audit_logs where action = 'UNLOCK' and target_id = ?", String.valueOf(s.id()))).isZero();
    }

    @Test
    void adminCannotLockSelfAndCannotLockLastAdmin() throws Exception {
        var a = withRole("ADMIN");
        lock(a, a.id(), "x").andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("self_lock"));

        // người giữ user.lock qua GRANT nhưng không phải admin: khóa quản trị viên duy nhất phải bị chặn
        var helper = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) select ?, id, 'GRANT' from permissions where code = 'user.lock'",
                helper.id());
        var sole = withRole("ADMIN");
        var keep = List.of(sole.id(), helper.id());
        locked = jdbc.queryForList("select id from users where status = 'ACTIVE'", Long.class).stream().filter(i -> !keep.contains(i)).toList();
        locked.forEach(i -> jdbc.update("update users set status = 'LOCKED' where id = ?", i));
        lock(helper, sole.id(), "x").andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("last_admin"));
        assertThat(statusOf(sole.id())).isEqualTo("ACTIVE");
        assertThat(count("select count(*) from audit_logs where action = 'LOCK' and target_id = ?", String.valueOf(sole.id()))).isZero();
    }

    @Test
    void listFiltersByRoleStatusAndQuery() throws Exception {
        var admin = withRole("ADMIN");
        var teacher = withRole("TEACHER");
        var s = register(newEmail(), PASSWORD);
        lock(admin, s.id(), "x").andExpect(status().isOk());

        list(admin, "?q=" + s.email().toUpperCase()).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(s.id())).andExpect(jsonPath("$.data[0].status").value("LOCKED"))
                .andExpect(jsonPath("$.data[0].roles[0]").value("STUDENT")).andExpect(jsonPath("$.data[0].createdAt").exists());
        list(admin, "?q=" + s.email() + "&status=ACTIVE").andExpect(jsonPath("$.data.length()").value(0));
        list(admin, "?q=" + s.email() + "&role=ADMIN").andExpect(jsonPath("$.data.length()").value(0));
        list(admin, "?q=" + s.email() + "&role=STUDENT").andExpect(jsonPath("$.data.length()").value(1));
        list(admin, "?q=" + teacher.email() + "&role=TEACHER&status=ACTIVE").andExpect(jsonPath("$.data.length()").value(1));
        list(admin, "?status=BAD").andExpect(status().isBadRequest());
        list(admin, "?limit=1").andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty());
    }
}
