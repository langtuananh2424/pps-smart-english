package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.auth.service.IdentityTokenVerifier;
import com.pps.smartenglish.auth.service.IdentityTokenVerifier.ExternalIdentity;
import com.pps.smartenglish.shared.web.EmailMask;
import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Học viên tự xóa tài khoản (soft delete, quyết định chủ dự án 2026-12-15). */
class AccountDeletionTest extends ApiTestBase {

    private static final String PASSWORD = "mat-khau-1";

    @MockitoBean IdentityTokenVerifier verifier;

    @BeforeEach
    void stubProvider() {
        when(verifier.provider()).thenReturn("GOOGLE");
    }

    private ResultActions delete(Account a, String password, String confirm) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("password", password);
        body.put("confirmIdentifier", confirm);
        return send(MockMvcRequestBuilders.post("/api/auth/account/delete").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), a.accessToken());
    }

    private long google(String subject, String email) throws Exception {
        when(verifier.verify("tok")).thenReturn(new ExternalIdentity(subject, email, "Gia Huy"));
        String body = post("/api/auth/oauth/google", Map.of("idToken", "tok", "dateOfBirth", "2000-01-01", "termsAccepted", true), newIp())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/user/id").asLong();
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    @Test
    void deletingKeepsTheDataButEndsEveryWayIn() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        Account other = login(email, PASSWORD); // phiên thứ hai trên thiết bị khác

        delete(a, PASSWORD, email.toUpperCase()).andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));

        // Soft delete: dòng và hồ sơ còn nguyên, email gốc chuyển sang deleted_email.
        assertThat(count("select count(*) from users where id = ? and status = 'DELETED' and deleted_at is not null and deleted_email = ?",
                a.id(), email)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select email from users where id = ?", String.class, a.id()))
                .isEqualTo("deleted-" + a.id() + "@deleted.invalid");
        // D-208: tên đăng nhập gốc giữ ở deleted_username, chỗ cũ nhường lại cho người khác.
        assertThat(count("select count(*) from users where id = ? and username = ? and deleted_username = ?",
                a.id(), "deleted-" + a.id(), usernameFor(email))).isEqualTo(1);
        assertThat(count("select count(*) from user_profiles where user_id = ?", a.id())).isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", a.id())).isZero();
        assertThat(count("select count(*) from audit_logs where action = 'SELF_DELETE' and target_id = ?", String.valueOf(a.id())))
                .isEqualTo(1);

        // Access token còn hạn bị từ chối ngay, refresh token của mọi thiết bị hết hiệu lực.
        send(get("/api/me"), other.accessToken()).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("account_deleted"));
        post("/api/auth/refresh", null, newIp(), new Cookie("refresh_token", other.refreshToken()))
                .andExpect(status().isUnauthorized());
        // Không đăng nhập lại được, kể cả bằng email giữ chỗ.
        post("/api/auth/login", Map.of("identifier", email, "password", PASSWORD), newIp()).andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", usernameFor(email), "password", PASSWORD), newIp()).andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", "deleted-" + a.id(), "password", PASSWORD), newIp()).andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", "deleted-" + a.id() + "@deleted.invalid", "password", PASSWORD), newIp())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void confirmsByUsernameAndAcceptsOldFieldName() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        delete(a, PASSWORD, usernameFor(email).toUpperCase()).andExpect(status().isNoContent());

        String other = newEmail();
        Account b = register(other, PASSWORD);
        send(MockMvcRequestBuilders.post("/api/auth/account/delete").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("password", PASSWORD, "confirmEmail", other))), b.accessToken())
                .andExpect(status().isNoContent());
    }

    @Test
    void emailCanBeUsedAgainForAFreshAccount() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        delete(a, PASSWORD, email).andExpect(status().isNoContent());

        Account again = register(email, "mat-khau-moi-2");
        assertThat(again.id()).isNotEqualTo(a.id());
        login(email, "mat-khau-moi-2");
    }

    @Test
    void wrongConfirmationChangesNothing() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);

        delete(a, PASSWORD, "khac-" + email).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.confirmIdentifier").exists());
        delete(a, "sai-mat-khau", email).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.password").exists());
        delete(a, null, email).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.password").exists());
        delete(a, PASSWORD, "").andExpect(status().isBadRequest());

        assertThat(count("select count(*) from users where id = ? and status = 'ACTIVE' and email = ?", a.id(), email)).isEqualTo(1);
        send(get("/api/me"), a.accessToken()).andExpect(status().isOk());
    }

    @Test
    void repeatedWrongPasswordsAreRateLimited() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        for (int i = 0; i < 5; i++) {
            delete(a, "sai-" + i, email).andExpect(status().isBadRequest());
        }
        delete(a, PASSWORD, email).andExpect(status().isTooManyRequests());
        assertThat(count("select count(*) from users where id = ? and status = 'ACTIVE'", a.id())).isEqualTo(1);
    }

    @Test
    void googleOnlyAccountConfirmsWithEmailAndNextGoogleLoginStartsFresh() throws Exception {
        String sub = "sub-" + UUID.randomUUID();
        String email = newEmail();
        long id = google(sub, email);
        String access = json.readTree(post("/api/auth/oauth/google",
                        Map.of("idToken", "tok", "dateOfBirth", "2000-01-01", "termsAccepted", true), newIp())
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        Account a = new Account(email, id, access, null);
        send(get("/api/me"), access).andExpect(jsonPath("$.hasPassword").value(false));

        delete(a, null, email).andExpect(status().isNoContent());

        assertThat(count("select count(*) from user_identities where user_id = ? and provider_subject = ?", id,
                "deleted:" + id + ":" + sub)).isEqualTo(1);
        long fresh = google(sub, email);
        assertThat(fresh).isNotEqualTo(id);
        assertThat(count("select count(*) from users where id = ? and status = 'DELETED'", id)).isEqualTo(1);
    }

    @Test
    void staffCannotDeleteThemselves() throws Exception {
        Account teacher = withRole("TEACHER");
        delete(teacher, PASSWORD, teacher.email()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("staff_account"));
        assertThat(count("select count(*) from users where id = ? and status = 'ACTIVE'", teacher.id())).isEqualTo(1);
    }

    @Test
    void unusedEmailLinksAndPushDevicesAreRetired() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        String verify = verificationTokenFor(email);
        jdbc.update("insert into push_subscriptions (user_id, endpoint) values (?, ?)", a.id(), "https://push.example/" + UUID.randomUUID());

        delete(a, PASSWORD, email).andExpect(status().isNoContent());

        assertThat(count("select count(*) from email_tokens where user_id = ? and used_at is null", a.id())).isZero();
        assertThat(count("select count(*) from push_subscriptions where user_id = ?", a.id())).isZero();
        post("/api/auth/verify-email", Map.of("token", verify), newIp()).andExpect(status().is4xxClientError());
    }

    @Test
    void activeClassMembershipsAreWithdrawnAndHistoryKept() throws Exception {
        String email = newEmail();
        Account a = register(email, PASSWORD);
        long course = insert("courses", Map.of("slug", "del-" + UUID.randomUUID(), "title", "Khóa xóa",
                "status", "PUBLISHED", "delivery_mode", "CLASS_BASED"));
        long room = insert("classes", Map.of("course_id", course, "name", "Lớp A",
                "starts_on", LocalDate.now().minusDays(10), "ends_on", LocalDate.now().plusDays(10), "mode", "ONLINE", "capacity", 20));
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                room, course, a.id(), course + ":" + a.id());

        delete(a, PASSWORD, email).andExpect(status().isNoContent());

        assertThat(count("select count(*) from class_members where user_id = ? and status = 'WITHDRAWN' and live_key is null "
                + "and left_at is not null and left_by = ?", a.id(), a.id())).isEqualTo(1);
    }

    @Test
    void staffSeeDeletedAccountsReadOnlyByOriginalEmail() throws Exception {
        Account admin = withRole("ADMIN");
        Account support = withRole("SUPPORT");
        String email = newEmail();
        Account a = register(email, PASSWORD);
        delete(a, PASSWORD, email).andExpect(status().isNoContent());

        send(get("/api/admin/accounts?status=DELETED&q=" + email), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(a.id()))
                .andExpect(jsonPath("$.data[0].email").value(EmailMask.mask(email)))
                .andExpect(jsonPath("$.data[0].status").value("DELETED"));
        send(MockMvcRequestBuilders.post("/api/admin/users/" + a.id() + "/lock").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reason", "thử"))), admin.accessToken())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("account_deleted"));
        send(MockMvcRequestBuilders.post("/api/admin/users/" + a.id() + "/unlock"), admin.accessToken())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("account_deleted"));

        send(get("/api/admin/support/students?q=" + email), support.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(a.id()))
                .andExpect(jsonPath("$[0].status").value("DELETED"));
        send(MockMvcRequestBuilders.post("/api/admin/support/students/" + a.id() + "/unlock").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reason", "thử"))), support.accessToken())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("account_deleted"));
        assertThat(count("select count(*) from users where id = ? and status = 'DELETED'", a.id())).isEqualTo(1);
    }
}
