package com.pps.smartenglish.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-07: admin sửa thông tin và đặt lại mật khẩu tài khoản. */
class AccountEditTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    /** Học viên chỉ được cấp riêng quyền user.lock, không có rbac.manage. */
    private Account lockOnly() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect, granted_by) "
                + "select ?, id, 'GRANT', ? from permissions where code = 'user.lock'", u.id(), u.id());
        return u;
    }

    private ResultActions update(Account by, long id, Map<String, String> fields) throws Exception {
        var body = new HashMap<>(fields);
        body.putIfAbsent("reason", "Học viên báo sai");
        return send(patch("/api/admin/users/" + id + "/account").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), by.accessToken());
    }

    private ResultActions reset(Account by, long id) throws Exception {
        return send(MockMvcRequestBuilders.post("/api/admin/users/" + id + "/reset-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Quên mật khẩu\"}"), by.accessToken());
    }

    private ResultActions signIn(String identifier, String password) throws Exception {
        return post("/api/auth/login", Map.of("identifier", identifier, "password", password), newIp());
    }

    private String passwordOf(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("password").asText();
    }

    private int audits(String action, long id) {
        return count("select count(*) from audit_logs where action = ? and target_type = 'USER' and target_id = ?", action, String.valueOf(id));
    }

    @Test
    void editsNameUsernameAndEmailThenOldLinksAndSessionsStop() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        String username = newUsername();
        String email = newEmail();
        update(admin, s.id(), Map.of("displayName", " Nguyễn An ", "username", username.toUpperCase(), "email", email.toUpperCase()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Nguyễn An"))
                .andExpect(jsonPath("$.username").value(username)).andExpect(jsonPath("$.email").value(email));

        assertThat(count("select count(*) from users where id = ? and email_verified_at is null", s.id())).isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", s.id())).isZero();
        // chỉ còn đúng một link xác thực mới gửi tới email mới
        assertThat(count("select count(*) from email_tokens where user_id = ? and used_at is null", s.id())).isEqualTo(1);
        signIn(s.email(), PASSWORD).andExpect(status().isUnauthorized());
        signIn(username, PASSWORD).andExpect(status().isOk());
        signIn(email, PASSWORD).andExpect(status().isOk());
        assertThat(audits("UPDATE", s.id())).isEqualTo(1);
    }

    @Test
    void sendingSameValuesChangesNothing() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        update(admin, s.id(), Map.of("email", s.email())).andExpect(status().isOk());
        assertThat(audits("UPDATE", s.id())).isZero();
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", s.id())).isPositive();
    }

    @Test
    void emptyEmailRemovesIt() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        update(admin, s.id(), Map.of("email", "")).andExpect(status().isOk()).andExpect(jsonPath("$.email").isEmpty());
        assertThat(count("select count(*) from email_tokens where user_id = ? and used_at is null", s.id())).isZero();
    }

    @Test
    void takenOrInvalidValuesAreReportedAtTheField() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        var other = register(newEmail(), PASSWORD);
        String otherName = jdbc.queryForObject("select username from users where id = ?", String.class, other.id());
        update(admin, s.id(), Map.of("email", other.email())).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.email").exists());
        // lỗi ở một ô thì không lưu ô nào
        update(admin, s.id(), Map.of("displayName", "Đổi dở", "username", otherName)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.username").exists());
        assertThat(count("select count(*) from user_profiles where user_id = ? and display_name = 'Đổi dở'", s.id())).isZero();
        for (var bad : java.util.List.of(Map.of("username", "a b"), Map.of("email", "khong-phai-email"), Map.of("displayName", "  "),
                Map.of("displayName", "A", "reason", " "))) {
            update(admin, s.id(), bad).andExpect(status().isBadRequest());
        }
        assertThat(audits("UPDATE", s.id())).isZero();
    }

    @Test
    void studentGetsTemporaryPasswordAndMustSetANewOne() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        var r = reset(admin, s.id()).andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        String pw = passwordOf(r);
        signIn(s.email(), PASSWORD).andExpect(status().isUnauthorized());
        signIn(s.email(), pw).andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(true));
        assertThat(audits("RESET_PASSWORD", s.id())).isEqualTo(1);
        assertThat(jdbc.queryForList("select cast(after_value as varchar) from audit_logs where action = 'RESET_PASSWORD' and target_id = ?",
                String.class, String.valueOf(s.id()))).noneMatch(v -> v.contains(pw));
    }

    @Test
    void staffGetsAPasswordThatWorksRightAwayAndSessionsStop() throws Exception {
        var admin = withRole("ADMIN");
        var teacher = withRole("TEACHER");
        var r = reset(admin, teacher.id()).andExpect(status().isOk()).andExpect(jsonPath("$.expiresAt").isEmpty());
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", teacher.id())).isZero();
        signIn(teacher.email(), PASSWORD).andExpect(status().isUnauthorized());
        signIn(teacher.email(), passwordOf(r)).andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(false));
    }

    @Test
    void onlyAllowedPeopleMayTouchTheRightAccounts() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        for (Account a : java.util.List.of(withRole("SUPPORT"), withRole("TRAINING_MANAGER"), register(newEmail(), PASSWORD))) {
            update(a, s.id(), Map.of("displayName", "X")).andExpect(status().isForbidden());
            reset(a, s.id()).andExpect(status().isForbidden());
        }
        update(admin, admin.id(), Map.of("displayName", "X")).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("self_edit"));
        reset(admin, admin.id()).andExpect(status().isConflict());
        reset(admin, 999_999_999L).andExpect(status().isNotFound());
        // người chỉ có user.lock không được chiếm tài khoản admin qua đặt lại mật khẩu hay đổi email
        var limited = lockOnly();
        reset(limited, admin.id()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("staff_account"));
        update(limited, admin.id(), Map.of("email", newEmail())).andExpect(status().isForbidden());
        reset(limited, s.id()).andExpect(status().isOk());
    }

    @Test
    void lockedOrDeletedAccountIsRefused() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        jdbc.update("update users set status = 'LOCKED' where id = ?", s.id());
        reset(admin, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("account_locked"));
        jdbc.update("update users set status = 'DELETED' where id = ?", s.id());
        reset(admin, s.id()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("account_deleted"));
        update(admin, s.id(), Map.of("displayName", "X")).andExpect(status().isConflict());
    }
}
