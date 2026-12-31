package com.pps.smartenglish.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.auth.service.IdentityTokenVerifier;
import com.pps.smartenglish.auth.service.IdentityTokenVerifier.ExternalIdentity;
import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.LockRace;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester #301 mục 2: đăng nhập Google nối tài khoản, xóa hai lần, và thứ tự khóa user / token / phiên / audit giữa các đường ghi. */
class AccountLockOrderTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String NEW_PASSWORD = "Password456!";

    @Autowired TransactionTemplate tx;
    @MockitoBean IdentityTokenVerifier verifier;

    @BeforeEach
    void stubProvider() {
        when(verifier.provider()).thenReturn("GOOGLE");
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private MockHttpServletResponse call(HttpMethod method, String url, Account who, Object body) throws Exception {
        return send(MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .header("X-Real-IP", newIp()), who.accessToken()).andReturn().getResponse();
    }

    private MockHttpServletResponse open(String url, Object body, Cookie... cookies) throws Exception {
        return post(url, body, newIp(), cookies).andReturn().getResponse();
    }

    private static Void ok(MockHttpServletResponse r) throws Exception {
        assertTrue(r.getStatus() < 300, r.getStatus() + " " + r.getContentAsString());
        return null;
    }

    private String code(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString()).at("/error/code").asText();
    }

    private MockHttpServletResponse delete(Account u) throws Exception {
        return call(HttpMethod.POST, "/api/auth/account/delete", u, Map.of("password", PASSWORD, "confirmIdentifier", u.email()));
    }

    private MockHttpServletResponse edit(Account admin, Account u, String email) throws Exception {
        return call(HttpMethod.PATCH, "/api/admin/users/" + u.id() + "/account", admin, Map.of("email", email, "reason", "thử"));
    }

    private MockHttpServletResponse reset(Account admin, Account u) throws Exception {
        return call(HttpMethod.POST, "/api/admin/users/" + u.id() + "/reset-password", admin, Map.of("reason", "thử"));
    }

    private MockHttpServletResponse refresh(Account u) throws Exception {
        return open("/api/auth/refresh", Map.of(), new Cookie("refresh_token", u.refreshToken()));
    }

    /** Token Google giả = "subject|email". */
    private MockHttpServletResponse google(String subject, String email) throws Exception {
        String token = subject + "|" + email;
        when(verifier.verify(token)).thenReturn(new ExternalIdentity(subject, email, "Chủ thật"));
        return open("/api/auth/oauth/google", Map.of("idToken", token, "dateOfBirth", "2000-01-01", "termsAccepted", true));
    }

    private Map<String, Object> user(long id) {
        return jdbc.queryForMap("select status, email, password_hash, email_verified_at from users where id = ?", id);
    }

    private int live(long id) {
        return count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", id);
    }

    @Test
    void googleLinkBehindALockKeepsTheAccountLockedAndOpensNoSession() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        var res = LockRace.run(tx, jdbc, () -> ok(call(HttpMethod.POST, "/api/admin/users/" + u.id() + "/lock", admin, Map.of("reason", "thử"))),
                () -> google("sub-" + UUID.randomUUID(), u.email()));
        assertEquals(403, res.getStatus(), res.getContentAsString());
        assertEquals("account_locked", code(res));
        assertEquals("LOCKED", user(u.id()).get("status"));
        assertEquals(0, live(u.id()));
    }

    /** Chủ hộp thư nối Google ngay sau khi người đăng ký trước đổi mật khẩu: mật khẩu và phiên của người kia phải mất hết. */
    @Test
    void googleLinkBehindAPasswordChangeStillWipesTheSquatter() throws Exception {
        var squatter = register(newEmail(), PASSWORD);
        ok(LockRace.run(tx, jdbc, () -> ok(call(HttpMethod.POST, "/api/auth/password", squatter, Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))),
                () -> google("sub-" + UUID.randomUUID(), squatter.email())));
        assertNull(user(squatter.id()).get("password_hash"));
        assertEquals(1, live(squatter.id())); // chỉ phiên Google
    }

    /** Email vừa chuyển đi hoặc tài khoản vừa tự xóa: Google không được nối vào tài khoản cũ. */
    @Test
    void googleLinkBehindAnEmailChangeOrDeleteDoesNotTouchTheOldAccount() throws Exception {
        var admin = admin();
        for (boolean deleted : new boolean[] {false, true}) {
            var u = register(newEmail(), PASSWORD);
            var res = LockRace.run(tx, jdbc, () -> ok(deleted ? delete(u) : edit(admin, u, newEmail())), () -> google("sub-" + UUID.randomUUID(), u.email()));
            assertTrue(res.getStatus() < 500, res.getContentAsString());
            assertEquals(0, count("select count(*) from user_identities where user_id = ?", u.id()));
        }
    }

    @Test
    void sameGoogleLinkTwiceDoesNotFailTheSecondClick() throws Exception {
        var u = register(newEmail(), PASSWORD);
        String sub = "sub-" + UUID.randomUUID();
        var res = LockRace.run(tx, jdbc, () -> ok(google(sub, u.email())), () -> google(sub, u.email()));
        assertEquals(1, count("select count(*) from user_identities where user_id = ?", u.id()));
        assertTrue(res.getStatus() < 500, res.getStatus() + " " + res.getContentAsString());
    }

    /** Người mới bấm Google hai lần: cả hai lần vào cùng một tài khoản vừa tạo. */
    @Test
    void firstGoogleLoginTwiceOpensTheSameNewAccount() throws Exception {
        String email = newEmail();
        String sub = "sub-" + UUID.randomUUID();
        var res = LockRace.run(tx, jdbc, () -> ok(google(sub, email)), () -> google(sub, email));
        ok(res);
        long id = jdbc.queryForObject("select id from users where email = ?", Long.class, email);
        assertEquals(id, json.readTree(res.getContentAsString()).at("/user/id").asLong());
        assertEquals(1, count("select count(*) from user_identities where user_id = ?", id));
        assertEquals(2, live(id));
    }

    @Test
    void deletingTwiceKeepsTheFirstDeletion() throws Exception {
        var u = register(newEmail(), PASSWORD);
        var res = LockRace.run(tx, jdbc, () -> ok(delete(u)), () -> delete(u));
        assertEquals(401, res.getStatus(), res.getContentAsString());
        assertEquals(u.email(), jdbc.queryForObject("select deleted_email from users where id = ?", String.class, u.id()));
        assertEquals(1, count("select count(*) from audit_logs where action = 'SELF_DELETE' and actor_id = ?", u.id()));
        register(u.email(), PASSWORD); // email gốc đã nhả
    }

    /** Token sai, đã dùng, sai mục đích và token của tài khoản đã xóa trả cùng mã; quên mật khẩu trả như nhau dù email có hay không. */
    @Test
    void tokenAndForgotResponsesRevealNothing() throws Exception {
        var u = register(newEmail(), PASSWORD);
        String verify = verificationTokenFor(u.email());
        var known = open("/api/auth/forgot-password", Map.of("identifier", u.email()));
        var unknown = open("/api/auth/forgot-password", Map.of("identifier", newEmail()));
        assertEquals(unknown.getStatus(), known.getStatus());
        assertEquals(unknown.getContentAsString(), known.getContentAsString());
        String resetToken = resetTokenFor(u.email());
        ok(delete(u));
        for (String token : List.of("khong-ton-tai", verify, resetToken)) {
            var r = open("/api/auth/reset-password", Map.of("token", token, "newPassword", NEW_PASSWORD));
            assertEquals(400, r.getStatus());
            assertEquals("invalid_token", code(r));
        }
        var v = open("/api/auth/verify-email", Map.of("token", verify));
        assertEquals("invalid_token", code(v));
    }

    /** Thu hồi mọi phiên phải trùm cả phiên đang xoay vòng dở, nếu không kẻ giữ refresh token cũ sống sót qua lần đặt lại mật khẩu. */
    @Test
    void adminResetBehindARefreshLeavesNoLiveSession() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD);
        ok(LockRace.run(tx, jdbc, () -> ok(refresh(u)), () -> reset(admin, u)));
        assertEquals(0, live(u.id()));
    }

    private interface Pair {
        List<Callable<MockHttpServletResponse>> make() throws Exception;
    }

    private void never5xx(String what, int rounds, Pair pair) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var bad = new ArrayList<String>();
        try {
            for (int i = 0; i < rounds; i++) {
                var calls = pair.make();
                var go = new CountDownLatch(1);
                var fs = calls.stream().map(c -> pool.submit(() -> { go.await(); return c.call(); })).toList();
                go.countDown();
                for (var f : fs) {
                    var r = f.get(30, TimeUnit.SECONDS);
                    if (r.getStatus() >= 500 || r.getContentAsString().contains("lock_conflict")) { // 409 vì khóa chéo cũng là lỗi thứ tự khóa
                        bad.add("vòng " + i + ": " + r.getStatus());
                    }
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(List.of(), bad, what);
    }

    @Test
    void linksFromEmailNeverDeadlockWithEditsAndDeletes() throws Exception {
        var admin = admin();
        never5xx("xác thực email đua với đổi email", 15, () -> {
            var u = register(newEmail(), PASSWORD);
            String t = verificationTokenFor(u.email());
            return List.of(() -> open("/api/auth/verify-email", Map.of("token", t)), () -> edit(admin, u, newEmail()));
        });
        never5xx("đặt lại qua link đua với admin đặt lại", 10, () -> {
            var u = register(newEmail(), PASSWORD);
            ok(open("/api/auth/forgot-password", Map.of("identifier", u.email())));
            String t = resetTokenFor(u.email());
            return List.of(() -> open("/api/auth/reset-password", Map.of("token", t, "newPassword", NEW_PASSWORD)), () -> reset(admin, u));
        });
        never5xx("xác thực email đua với tự xóa", 10, () -> {
            var u = register(newEmail(), PASSWORD);
            String t = verificationTokenFor(u.email());
            return List.of(() -> open("/api/auth/verify-email", Map.of("token", t)), () -> delete(u));
        });
    }

    /** refresh khóa phiên rồi chèn phiên mới (khóa ngoại tới user); đổi email khóa user rồi thu hồi phiên. */
    @Test
    void refreshNeverDeadlocksWithAnEmailChange() throws Exception {
        var admin = admin();
        never5xx("refresh đua với đổi email", 40, () -> {
            var u = register(newEmail(), PASSWORD);
            return List.of(() -> refresh(u), () -> edit(admin, u, newEmail()));
        });
    }

    /** Đổi email ghi cột có unique nên giữ khóa mạnh; audit của bên kia cần khóa ngoại tới chính người đó. */
    @Test
    void adminsChangingEachOthersEmailNeverDeadlock() throws Exception {
        never5xx("hai admin đổi email của nhau", 12, () -> {
            var a = admin();
            var b = admin();
            return List.of(() -> edit(a, b, newEmail()), () -> edit(b, a, newEmail()));
        });
    }

    /** Lưới an toàn: khóa chéo còn sót thì trả 409 cho thử lại, không ghi dở, và gọi lại là được. */
    @Test
    void lockConflictIsARetryable409AndWritesNothing() throws Exception {
        var admin = admin();
        var u = register(newEmail(), PASSWORD); // id lớn hơn admin nên request giữ admin rồi chờ u
        String url = "/api/admin/users/" + u.id() + "/lock";
        var pool = Executors.newSingleThreadExecutor();
        try {
            var res = tx.execute(t -> {
                jdbc.queryForList("select id from users where id = ? for update", u.id());
                var f = pool.submit(() -> call(HttpMethod.POST, url, admin, Map.of("reason", "thử")));
                try {
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
                    while (jdbc.queryForObject("select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'", Integer.class) == 0) {
                        assertTrue(System.nanoTime() < deadline, "request không chờ khóa");
                        Thread.sleep(20);
                    }
                    jdbc.queryForList("select id from users where id = ? for update", admin.id()); // bên chờ trước (request) bị hủy
                    return f.get(20, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            assertEquals(409, res.getStatus(), res.getContentAsString());
            assertEquals("lock_conflict", code(res));
            assertTrue(json.readTree(res.getContentAsString()).at("/error/retryable").asBoolean());
        } finally {
            pool.shutdownNow();
        }
        assertEquals("ACTIVE", user(u.id()).get("status"));
        ok(call(HttpMethod.POST, url, admin, Map.of("reason", "thử")));
    }
}
