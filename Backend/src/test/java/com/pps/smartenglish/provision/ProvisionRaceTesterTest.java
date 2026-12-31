package com.pps.smartenglish.provision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.LockRace;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester #301 mục 2: nhập lô, giáo vụ cấp lại mật khẩu và link mời đua với khóa, tự xóa, sửa tài khoản. */
class ProvisionRaceTesterTest extends ProvisionTestBase {

    private static final String NEW_PASSWORD = "mat-khau-moi-1";

    @Autowired TransactionTemplate tx;

    private MockHttpServletResponse call(HttpMethod method, String url, Account who, Object body) throws Exception {
        return send(MockMvcRequestBuilders.request(method, url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .header("X-Real-IP", newIp()), who.accessToken()).andReturn().getResponse();
    }

    private static Void ok(MockHttpServletResponse r) throws Exception {
        assertTrue(r.getStatus() < 300, r.getStatus() + " " + r.getContentAsString());
        return null;
    }

    private String code(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString()).at("/error/code").asText();
    }

    private Map<String, Object> user(long id) {
        return jdbc.queryForMap("select username, email, status, password_hash, temp_password_expires_at, setup_pending, date_of_birth, terms_version, email_verified_at from users where id = ?", id);
    }

    private int live(long id) {
        return count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", id);
    }

    /** Học viên chờ thiết lập, mời qua email; trả [id, email]. */
    private Object[] invited(Account admin, long course) throws Exception {
        String email = newEmail();
        confirm(batch(course, null, "INVITE", null, List.of(row(1, email, "Học viên", "2000-01-01"))), admin.accessToken());
        return new Object[] {userId(email), email};
    }

    private Map<String, Object> reissue(long course, String delivery, String email) {
        var b = batch(course, null, delivery, null, List.of(row(1, email, "Học viên", null)));
        b.put("reissuePending", true);
        return b;
    }

    private MockHttpServletResponse setup(String token) throws Exception {
        return post("/api/auth/setup/invite", Map.of("token", token, "newPassword", NEW_PASSWORD, "dateOfBirth", "2000-01-01", "termsAccepted", true), newIp())
                .andReturn().getResponse();
    }

    /** Lô đã lập kế hoạch rồi đứng chờ khóa dòng: tài khoản vừa bị khóa hoặc tự xóa thì hủy cả lô, không ghi gì. */
    @Test
    void reissueBatchBehindLockOrDeleteWritesNothing() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("SELF_PACED");
        for (String status : List.of("LOCKED", "DELETED")) {
            for (String delivery : List.of("TEMP_PASSWORD", "INVITE")) {
                var u = invited(admin, course);
                long id = (long) u[0];
                var res = LockRace.run(tx, jdbc, () -> jdbc.update("update users set status = ? where id = ?", status, id),
                        () -> call(HttpMethod.POST, BASE, admin, reissue(course, delivery, (String) u[1])));
                assertEquals(409, res.getStatus(), res.getContentAsString());
                assertEquals("provision_conflict", code(res));
                var row = user(id);
                assertEquals(status, row.get("status"));
                assertNull(row.get("password_hash"));
                assertNull(row.get("temp_password_expires_at"));
                assertEquals(1, count("select count(*) from email_tokens where user_id = ? and purpose = 'INVITE'", id));
            }
        }
    }

    /** Học viên vừa tự thiết lập xong trong lúc lô chờ: kế hoạch cũ không được đè mật khẩu của họ bằng mật khẩu tạm. */
    @Test
    void reissueBatchBehindACompletedSetupKeepsTheStudentsPassword() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("SELF_PACED");
        var u = invited(admin, course);
        String token = inviteTokenFor((String) u[1]);
        LockRace.run(tx, jdbc, () -> ok(setup(token)), () -> call(HttpMethod.POST, BASE, admin, reissue(course, "TEMP_PASSWORD", (String) u[1])));
        var row = user((long) u[0]);
        assertEquals(false, row.get("setup_pending"));
        assertTrue(new BCryptPasswordEncoder().matches(NEW_PASSWORD, (String) row.get("password_hash")), "mật khẩu học viên tự đặt bị lô nhập ghi đè");
    }

    /** Refresh trong StudentAccounts.locked chạy ngay sau khi tạo tài khoản: không được mất trường nào vừa ghi. */
    @Test
    void newAccountsKeepEveryFieldAndTheirCredentialWorks() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("CLASS_BASED");
        long cls = newClass(course, 10);
        String a = newEmail();
        String b = newEmail();
        JsonNode res = confirm(batch(course, cls, "TEMP_PASSWORD", null, List.of(row(1, a, "Học viên A", "2001-02-03"), row(2, usernameFor(b), null, "Học viên B", null))), admin.accessToken());
        for (int i = 0; i < 2; i++) {
            long id = userIdByUsername(usernameFor(i == 0 ? a : b));
            var row = user(id);
            assertEquals(i == 0 ? a : null, row.get("email"));
            assertEquals(i == 0 ? "2001-02-03" : null, row.get("date_of_birth") == null ? null : row.get("date_of_birth").toString());
            assertEquals(true, row.get("setup_pending"));
            assertNotNull(row.get("temp_password_expires_at"));
            assertEquals(i == 0 ? "Học viên A" : "Học viên B", jdbc.queryForObject("select display_name from user_profiles where user_id = ?", String.class, id));
            assertEquals(1, count("select count(*) from class_members where user_id = ? and class_id = ? and status = 'ACTIVE'", id, cls));
            assertEquals(1, count("select count(*) from user_course_enrollments where user_id = ? and course_id = ?", id, course));
            login(usernameFor(i == 0 ? a : b), res.at("/rows/" + i + "/tempPassword").asText());
        }
        String c = newEmail();
        confirm(batch(course, null, "INVITE", null, List.of(row(1, c, "Học viên C", "2001-02-03"))), admin.accessToken());
        ok(setup(inviteTokenFor(c)));
        login(c, NEW_PASSWORD);
    }

    @Test
    void staffResetBehindLockDeleteOrRenameWritesNothing() throws Exception {
        var admin = withRole("ADMIN");
        for (String change : List.of("status = 'LOCKED'", "status = 'DELETED', username = 'x' || id", "username = 'y' || id")) {
            var u = register(newEmail(), PASSWORD);
            String username = usernameFor(u.email());
            Object hash = user(u.id()).get("password_hash");
            var res = LockRace.run(tx, jdbc, () -> jdbc.update("update users set " + change + " where id = ?", u.id()),
                    () -> call(HttpMethod.POST, BASE + "/reset-password", admin, Map.of("username", username)));
            assertEquals(400, res.getStatus(), change + " " + res.getContentAsString());
            assertEquals(hash, user(u.id()).get("password_hash"), change);
            assertEquals(false, user(u.id()).get("setup_pending"), change);
        }
    }

    /** Cấp lại mật khẩu sau khi học viên vừa tự đổi: bản sau thắng trọn vẹn, không phiên nào của mật khẩu cũ còn sống. */
    @Test
    void staffResetBehindAPasswordChangeWinsCompletely() throws Exception {
        var admin = withRole("ADMIN");
        var u = register(newEmail(), PASSWORD);
        var res = LockRace.run(tx, jdbc, () -> ok(call(HttpMethod.POST, "/api/auth/password", u, Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))),
                () -> call(HttpMethod.POST, BASE + "/reset-password", admin, Map.of("username", usernameFor(u.email()))));
        ok(res);
        assertEquals(0, live(u.id()));
        assertEquals(true, user(u.id()).get("setup_pending"));
        login(u.email(), json.readTree(res.getContentAsString()).get("tempPassword").asText());
    }

    @Test
    void inviteBehindLockOrDeleteOpensNoSessionAndKeepsOldErrorCodes() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("SELF_PACED");
        for (var c : new String[][] {{"LOCKED", "403", "account_locked"}, {"DELETED", "400", "invalid_token"}}) {
            var u = invited(admin, course);
            String token = inviteTokenFor((String) u[1]);
            var res = LockRace.run(tx, jdbc, () -> jdbc.update("update users set status = ? where id = ?", c[0], u[0]), () -> setup(token));
            assertEquals(c[1], String.valueOf(res.getStatus()), res.getContentAsString());
            assertEquals(c[2], code(res));
            assertEquals(0, live((long) u[0]));
            assertNull(user((long) u[0]).get("password_hash"));
        }
    }

    @Test
    void sameInviteTwiceOpensExactlyOneSession() throws Exception {
        var u = invited(withRole("ADMIN"), course("SELF_PACED"));
        String token = inviteTokenFor((String) u[1]);
        var res = LockRace.run(tx, jdbc, () -> ok(setup(token)), () -> setup(token));
        assertEquals(400, res.getStatus());
        assertEquals("invalid_token", code(res));
        assertEquals(1, live((long) u[0]));
    }

    /** Admin đổi email rồi link gửi tới hộp thư cũ mới được bấm: link cũ phải hỏng, email mới chưa xác thực. */
    @Test
    void oldInviteBehindAnEmailChangeIsRejected() throws Exception {
        var admin = withRole("ADMIN");
        var u = invited(admin, course("SELF_PACED"));
        String token = inviteTokenFor((String) u[1]);
        var res = LockRace.run(tx, jdbc, () -> ok(call(HttpMethod.PATCH, "/api/admin/users/" + u[0] + "/account", admin, Map.of("email", newEmail(), "reason", "thử"))),
                () -> setup(token));
        assertEquals(400, res.getStatus(), res.getContentAsString());
        assertNull(user((long) u[0]).get("email_verified_at"));
        assertEquals(0, live((long) u[0]));
    }

    private void neverFails(String what, int rounds, int delayMs, java.util.function.IntFunction<Callable<MockHttpServletResponse>[]> pair) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var bad = new ArrayList<String>();
        try {
            for (int i = 0; i < rounds; i++) {
                var calls = pair.apply(i);
                var go = new CountDownLatch(1);
                var x = pool.submit(() -> { go.await(); return calls[0].call(); });
                int wait = delayMs * i;
                var y = pool.submit(() -> { go.await(); Thread.sleep(wait); return calls[1].call(); });
                go.countDown();
                for (var f : List.of(x, y)) {
                    var r = f.get(60, TimeUnit.SECONDS);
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

    /** Lô khóa lớp rồi khóa từng học viên; tự xóa khóa học viên rồi khóa lớp. */
    @Test
    @SuppressWarnings("unchecked")
    void batchForAClassNeverDeadlocksWithAMemberDeletingTheirAccount() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("CLASS_BASED");
        neverFails("nhập lô đua với tự xóa tài khoản", 10, 15, i -> {
            try {
                long cls = newClass(course, 100);
                var rows = new ArrayList<Map<String, Object>>();
                for (int k = 0; k < 25; k++) {
                    rows.add(row(k + 1, newEmail(), "HV", null));
                }
                var u = register(newEmail(), PASSWORD);
                rows.add(row(26, u.email(), "HV", null));
                confirm(batch(course, cls, "INVITE", null, List.of(rows.get(25))), admin.accessToken());
                var b = batch(course, cls, "INVITE", null, rows);
                b.put("accessUntil", java.time.LocalDate.now(VN).plusMonths(9).toString());
                return new Callable[] {() -> call(HttpMethod.POST, BASE, admin, b),
                        () -> call(HttpMethod.POST, "/api/auth/account/delete", u, Map.of("password", PASSWORD, "confirmIdentifier", u.email()))};
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void twoBatchesListingTheSameStudentsInOppositeOrderNeverDeadlock() throws Exception {
        var admin = withRole("ADMIN");
        var rows = new ArrayList<Map<String, Object>>();
        for (int k = 0; k < 12; k++) {
            rows.add(row(k + 1, register(newEmail(), PASSWORD).email(), "HV", null));
        }
        var reversed = new ArrayList<>(rows);
        Collections.reverse(reversed);
        neverFails("hai lô ngược thứ tự dòng", 8, 0, i -> {
            var one = batch(course("SELF_PACED"), null, "INVITE", null, rows);
            var two = batch(course("SELF_PACED"), null, "INVITE", null, reversed);
            return new Callable[] {() -> call(HttpMethod.POST, BASE, admin, one), () -> call(HttpMethod.POST, BASE, admin, two)};
        });
    }
}
