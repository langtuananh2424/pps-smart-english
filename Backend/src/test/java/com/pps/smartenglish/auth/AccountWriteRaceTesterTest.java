package com.pps.smartenglish.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.LockRace;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester #301 mục 2: các đường ghi users thật (qua API) đua với nhau sau khi User chỉ ghi cột đã đổi. */
class AccountWriteRaceTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String NEW_PASSWORD = "Password456!";

    @Autowired TransactionTemplate tx;

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private MockHttpServletResponse call(HttpMethod method, String url, Account who, Object body) throws Exception {
        return send(MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .header("X-Real-IP", newIp()), who.accessToken()).andReturn().getResponse();
    }

    private MockHttpServletResponse lock(Account actor, long id) throws Exception {
        return call(HttpMethod.POST, "/api/admin/users/" + id + "/lock", actor, Map.of("reason", "thử"));
    }

    private MockHttpServletResponse changePassword(Account u) throws Exception {
        return call(HttpMethod.POST, "/api/auth/password", u, Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD));
    }

    private String status(long id) {
        return jdbc.queryForObject("select status from users where id = ?", String.class, id);
    }

    private static Void ok(MockHttpServletResponse r) throws Exception {
        assertTrue(r.getStatus() < 300, r.getStatus() + " " + r.getContentAsString());
        return null;
    }

    @Test
    void passwordChangeWaitingBehindALockLeavesTheAccountLockedAndGetsNoUsableSession() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        var res = LockRace.run(tx, jdbc, () -> ok(lock(admin, u.id())), () -> changePassword(u));
        assertEquals("LOCKED", status(u.id()));
        assertTrue(res.getStatus() < 500, res.getContentAsString());
        Cookie issued = res.getCookie("refresh_token");
        if (issued != null && !issued.getValue().isEmpty()) {
            assertTrue(post("/api/auth/refresh", Map.of(), newIp(), issued).andReturn().getResponse().getStatus() >= 400);
        }
        assertTrue(post("/api/auth/login", Map.of("identifier", u.email(), "password", NEW_PASSWORD), newIp()).andReturn().getResponse().getStatus() >= 400);
    }

    @Test
    void lockWaitingBehindAPasswordChangeKeepsBothWrites() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        var res = LockRace.run(tx, jdbc, () -> ok(changePassword(u)), () -> lock(admin, u.id()));
        assertEquals(200, res.getStatus());
        assertEquals("LOCKED", status(u.id()));
        ok(call(HttpMethod.POST, "/api/admin/users/" + u.id() + "/unlock", admin, Map.of("reason", "thử")));
        login(u.email(), NEW_PASSWORD); // mật khẩu mới còn nguyên sau khi khóa rồi mở
    }

    @Test
    void everyWritePathStillMovesUpdatedAt() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        String base = "/api/admin/users/" + u.id();
        assertMoves(u.id(), () -> ok(changePassword(u)));
        assertMoves(u.id(), () -> ok(call(HttpMethod.PATCH, base + "/account", admin, Map.of("username", newUsername(), "reason", "thử"))));
        assertMoves(u.id(), () -> ok(call(HttpMethod.PATCH, base + "/account", admin, Map.of("email", newEmail(), "reason", "thử"))));
        assertMoves(u.id(), () -> ok(call(HttpMethod.POST, base + "/reset-password", admin, Map.of("reason", "thử"))));
        assertMoves(u.id(), () -> ok(lock(admin, u.id())));
        assertMoves(u.id(), () -> ok(call(HttpMethod.POST, base + "/unlock", admin, Map.of("reason", "thử"))));
    }

    private void assertMoves(long id, java.util.concurrent.Callable<?> write) throws Exception {
        jdbc.update("update users set updated_at = '2020-01-01T00:00:00Z' where id = ?", id);
        write.call();
        assertEquals(1, count("select count(*) from users where id = ? and updated_at > '2021-01-01T00:00:00Z'", id));
    }

    /**
     * Lỗ hổng do @DynamicUpdate: admin đổi email trong lúc chủ hộp thư cũ bấm link xác thực. changeEmail đặt null lên cột vốn đã null
     * nên Hibernate không ghi cột đó, email mới thành "đã xác thực" dù chưa ai mở hộp thư mới.
     */
    @Test
    void emailChangedWhileTheOldOneIsBeingVerifiedIsNotMarkedVerified() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        String token = verificationTokenFor(u.email());
        String fresh = newEmail();
        var res = LockRace.run(tx, jdbc,
                () -> ok(post("/api/auth/verify-email", Map.of("token", token), newIp()).andReturn().getResponse()),
                () -> call(HttpMethod.PATCH, "/api/admin/users/" + u.id() + "/account", admin, Map.of("email", fresh, "reason", "thử")));
        if (res.getStatus() == 200) {
            assertEquals(fresh, jdbc.queryForObject("select email from users where id = ?", String.class, u.id()));
            assertNull(jdbc.queryForObject("select email_verified_at from users where id = ?", Object.class, u.id()), "email mới chưa được xác thực");
        }
    }

    /** Cùng lớp lỗi: admin đặt lại mật khẩu xen vào lúc người dùng đang đổi; hạn mật khẩu tạm không được dính vào mật khẩu tự đặt. */
    @Test
    void ownPasswordDoesNotInheritTheTemporaryExpiryOfAConcurrentReset() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        LockRace.run(tx, jdbc, () -> ok(call(HttpMethod.POST, "/api/admin/users/" + u.id() + "/reset-password", admin, Map.of("reason", "thử"))),
                () -> changePassword(u));
        var row = jdbc.queryForMap("select password_hash, temp_password_expires_at, setup_pending from users where id = ?", u.id());
        boolean own = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches(NEW_PASSWORD, (String) row.get("password_hash"));
        if (own) {
            assertNull(row.get("temp_password_expires_at"));
        }
    }

    private List<Long> lockOthers(Account... keep) {
        var ids = java.util.Arrays.stream(keep).map(Account::id).toList();
        var others = jdbc.queryForList("select id from users where status = 'ACTIVE'", Long.class).stream().filter(i -> !ids.contains(i)).toList();
        others.forEach(i -> jdbc.update("update users set status = 'LOCKED' where id = ?", i));
        return others;
    }

    @Test
    void secondOfTheLastTwoAdminsCannotLockTheFirst() throws Exception {
        var a = admin();
        var b = admin();
        var others = lockOthers(a, b);
        try {
            var res = LockRace.run(tx, jdbc, () -> ok(lock(a, b.id())), () -> lock(b, a.id()));
            assertEquals(409, res.getStatus(), res.getContentAsString());
            assertEquals("ACTIVE", status(a.id()));
            assertEquals("LOCKED", status(b.id()));
        } finally {
            others.forEach(i -> jdbc.update("update users set status = 'ACTIVE' where id = ?", i));
        }
    }

    /** Còn quản trị viên thứ ba nên cả hai lệnh khóa đều hợp lệ: chỗ dễ deadlock nhất vì không bên nào bị chặn sớm. */
    @Test
    void adminsLockingEachOtherNeverDeadlock() throws Exception {
        admin();
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 12; i++) {
                var a = admin();
                var b = admin();
                var go = new CountDownLatch(1);
                var ab = pool.submit(() -> { go.await(); return lock(a, b.id()); });
                var ba = pool.submit(() -> { go.await(); return lock(b, a.id()); });
                go.countDown();
                for (var f : List.of(ab, ba)) {
                    var r = f.get(20, TimeUnit.SECONDS);
                    assertTrue(List.of(200, 401, 403, 409).contains(r.getStatus()), "vòng " + i + ": " + r.getStatus() + " " + r.getContentAsString());
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
