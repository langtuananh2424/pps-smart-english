package com.pps.smartenglish.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.LockRace;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-ADM-07, FR-AUTH-02: ghi user song song không được làm mất khóa hoặc làm sống lại tài khoản đã xóa. */
class AccountStatusRaceTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    @Autowired UserRepository users;
    @Autowired TransactionTemplate tx;

    private String statusOf(long id) {
        return jdbc.queryForObject("select status from users where id = ?", String.class, id);
    }

    @Test
    void passwordChangeDoesNotOverwriteConcurrentLock() throws Exception {
        long id = register(newEmail(), PASSWORD).id();
        tx.executeWithoutResult(t -> {
            var user = users.findById(id).orElseThrow(); // đọc lúc còn ACTIVE
            user.setPasswordHash("new-hash");
            CompletableFuture.runAsync(() -> jdbc.update("update users set status = 'LOCKED' where id = ?", id)).join();
        });
        assertEquals("LOCKED", statusOf(id));
        assertEquals("new-hash", jdbc.queryForObject("select password_hash from users where id = ?", String.class, id));
    }

    /** Chạy request trong lúc một transaction khác (tự xóa hoặc khóa) đang giữ dòng user; trả mã HTTP. */
    private int during(long id, String newStatus, MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return LockRace.run(tx, jdbc, () -> jdbc.update("update users set status = ? where id = ?", newStatus, id),
                () -> send(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), token)
                        .andReturn().getResponse().getStatus());
    }

    private String adminToken() throws Exception {
        var admin = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", admin.id());
        return login(admin.email(), PASSWORD).accessToken();
    }

    private String column(String column, long id) {
        return jdbc.queryForObject("select " + column + "::text from users where id = ?", String.class, id);
    }

    private int liveSessions(long id) {
        return count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null and replaced_at is null", id);
    }

    @Test
    void passwordChangeBehindLockGetsNoSession() throws Exception {
        var u = register(newEmail(), PASSWORD);
        String hash = column("password_hash", u.id());
        int sessions = liveSessions(u.id());
        assertEquals(403, during(u.id(), "LOCKED", MockMvcRequestBuilders.post("/api/auth/password"), u.accessToken(),
                Map.of("currentPassword", PASSWORD, "newPassword", "Password456!")));
        assertEquals(sessions, liveSessions(u.id()));
        assertEquals(hash, column("password_hash", u.id()));
    }

    @Test
    void setupBehindLockGetsNoSession() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("update users set setup_pending = true where id = ?", u.id());
        String hash = column("password_hash", u.id());
        int sessions = liveSessions(u.id());
        assertEquals(403, during(u.id(), "LOCKED", MockMvcRequestBuilders.post("/api/auth/setup"), u.accessToken(),
                Map.of("newPassword", "Password456!", "dateOfBirth", "2000-01-01", "termsAccepted", true)));
        assertEquals(sessions, liveSessions(u.id()));
        assertEquals(hash, column("password_hash", u.id()));
    }

    @Test
    void adminEditBehindSelfDeleteWritesNothing() throws Exception {
        String token = adminToken();
        long id = register(newEmail(), PASSWORD).id();
        String username = column("username", id);
        assertEquals(409, during(id, "DELETED", patch("/api/admin/users/" + id + "/account"), token,
                Map.of("username", newUsername(), "email", newEmail(), "reason", "thử")));
        assertEquals(username, column("username", id));
    }

    @Test
    void adminResetBehindSelfDeleteWritesNothing() throws Exception {
        String token = adminToken();
        long id = register(newEmail(), PASSWORD).id();
        String hash = column("password_hash", id);
        assertEquals(409, during(id, "DELETED", MockMvcRequestBuilders.post("/api/admin/users/" + id + "/reset-password"), token, Map.of("reason", "thử")));
        assertEquals(hash, column("password_hash", id));
    }

    @Test
    void supportUnlockBehindSelfDeleteDoesNotReviveTheAccount() throws Exception {
        String token = adminToken();
        long id = register(newEmail(), PASSWORD).id();
        jdbc.update("update users set status = 'LOCKED' where id = ?", id);
        assertEquals(409, during(id, "DELETED", MockMvcRequestBuilders.post("/api/admin/support/students/" + id + "/unlock"), token, Map.of("reason", "thử")));
        assertEquals("DELETED", statusOf(id));
    }

    private void adminActionDuringDelete(String action, String initialStatus) throws Exception {
        var admin = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", admin.id());
        String token = login(admin.email(), PASSWORD).accessToken();
        long id = register(newEmail(), PASSWORD).id();
        jdbc.update("update users set status = ? where id = ?", initialStatus, id);

        int status = LockRace.run(tx, jdbc,
                () -> jdbc.update("update users set status = 'DELETED', deleted_at = CURRENT_TIMESTAMP where id = ?", id),
                () -> send(MockMvcRequestBuilders.post("/api/admin/users/" + id + "/" + action).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reason", "spam"))), token).andReturn().getResponse().getStatus());

        assertEquals("DELETED", statusOf(id));
        assertEquals(409, status);
    }

    @Test
    void lockWaitsForSelfDeleteAndDoesNotReviveTheAccount() throws Exception {
        adminActionDuringDelete("lock", "ACTIVE");
    }

    @Test
    void unlockWaitsForSelfDeleteAndDoesNotReviveTheAccount() throws Exception {
        adminActionDuringDelete("unlock", "LOCKED");
    }
}
