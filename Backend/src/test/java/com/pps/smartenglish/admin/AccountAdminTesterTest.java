package com.pps.smartenglish.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester FR-ADM-07, D-184: phân quyền qua override, đua khóa chéo, biên lý do/limit/cursor, LIKE escape, token còn hạn sau khi khóa. */
class AccountAdminTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private final List<Long> restore = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        restore.forEach(id -> jdbc.update("update users set status = 'ACTIVE' where id = ?", id));
        restore.clear();
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private void override(long userId, String perm, String effect) {
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) select ?, id, ? from permissions where code = ?",
                userId, effect, perm);
    }

    private ResultActions lock(Account by, long id, Object reason) throws Exception {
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
    void grantedUserLockLetsNonAdminStaffUseAllThreeApisButNotRbac() throws Exception {
        var support = withRole("SUPPORT");
        override(support.id(), "user.lock", "GRANT");
        var target = register(newEmail(), PASSWORD);
        list(support, "?q=" + target.email()).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        lock(support, target.id(), "spam").andExpect(status().isOk());
        unlock(support, target.id()).andExpect(status().isOk());
        send(get("/api/admin/roles"), support.accessToken()).andExpect(status().isForbidden()); // không kéo theo rbac.manage
    }

    @Test
    void revokedUserLockBlocksAdminOnAllThreeApis() throws Exception {
        var admin = withRole("ADMIN");
        override(admin.id(), "user.lock", "REVOKE");
        var target = register(newEmail(), PASSWORD);
        list(admin, "").andExpect(status().isForbidden());
        lock(admin, target.id(), "x").andExpect(status().isForbidden());
        unlock(admin, target.id()).andExpect(status().isForbidden());
        assertThat(statusOf(target.id())).isEqualTo("ACTIVE");
    }

    @Test
    void anonymousGets401OnAllThreeApis() throws Exception {
        mvc.perform(get("/api/admin/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post("/api/admin/users/1/lock").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post("/api/admin/users/1/unlock")).andExpect(status().isUnauthorized());
    }

    /** Hai admin cuối cùng khóa nhau cùng lúc: tối đa một bên thành công, luôn còn một admin hoạt động. */
    @Test
    void twoLastAdminsLockingEachOtherConcurrentlyLeaveOneActive() throws Exception {
        var a = withRole("ADMIN");
        var b = withRole("ADMIN");
        var keep = List.of(a.id(), b.id());
        var others = jdbc.queryForList("select id from users where status = 'ACTIVE'", Long.class).stream().filter(i -> !keep.contains(i)).toList();
        restore.addAll(others);
        restore.addAll(keep);
        others.forEach(i -> jdbc.update("update users set status = 'LOCKED' where id = ?", i));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Future<Integer> ab = pool.submit(() -> { start.await(); return lock(a, b.id(), "race").andReturn().getResponse().getStatus(); });
            Future<Integer> ba = pool.submit(() -> { start.await(); return lock(b, a.id(), "race").andReturn().getResponse().getStatus(); });
            start.countDown();
            var codes = List.of(ab.get(30, TimeUnit.SECONDS), ba.get(30, TimeUnit.SECONDS));
            // Bên chậm hơn bị 409 last_admin, hoặc 401 account_locked nếu bên kia đã khóa xong trước khi token được kiểm
            assertThat(codes).filteredOn(c -> c == 200).hasSize(1);
            assertThat(codes).filteredOn(c -> c != 200).allMatch(c -> c == 409 || c == 401);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("select count(*) from users where id in (?, ?) and status = 'ACTIVE'", a.id(), b.id())).isEqualTo(1);
    }

    /** Lỗ hổng: JWT 15 phút còn hiệu lực sau khi khóa; admin bị khóa tự mở khóa mình và khóa ngược người đã khóa. */
    @Test
    void lockedAdminCannotUseStillValidAccessTokenToUnlockSelf() throws Exception {
        var a = withRole("ADMIN");
        var b = withRole("ADMIN");
        restore.addAll(List.of(a.id(), b.id()));
        lock(a, b.id(), "xâm nhập").andExpect(status().isOk());
        unlock(b, b.id()).andExpect(status().is4xxClientError());
        assertThat(statusOf(b.id())).isEqualTo("LOCKED");
    }

    @Test
    void lockedStudentAccessTokenIsRejected() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        restore.add(s.id());
        lock(admin, s.id(), "gian lận").andExpect(status().isOk());
        send(get("/api/me/permissions"), s.accessToken()).andExpect(status().is4xxClientError());
    }

    @Test
    void reasonBoundaryAndAuditCarriesActorAndStrippedReason() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        restore.add(s.id());
        lock(admin, s.id(), "\t\n ").andExpect(status().isBadRequest());
        lock(admin, s.id(), "đ".repeat(501)).andExpect(status().isBadRequest());
        assertThat(statusOf(s.id())).isEqualTo("ACTIVE");
        String r500 = "đ".repeat(500);
        lock(admin, s.id(), r500).andExpect(status().isOk());
        assertThat(count("select count(*) from audit_logs where action = 'LOCK' and target_type = 'USER' and target_id = ? and actor_id = ? and reason = ?",
                String.valueOf(s.id()), admin.id(), r500)).isEqualTo(1);
        unlock(admin, s.id()).andExpect(status().isOk());
        assertThat(count("select count(*) from audit_logs where action = 'UNLOCK' and target_id = ? and actor_id = ? and reason is null",
                String.valueOf(s.id()), admin.id())).isEqualTo(1);
    }

    @Test
    void queryTreatsLikeWildcardsLiterally() throws Exception {
        var admin = withRole("ADMIN");
        String tok = UUID.randomUUID().toString().substring(0, 8);
        var u = register("lk_" + tok + "@example.com", PASSWORD);
        list(admin, "?q=" + enc("lk_" + tok)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(u.id()));
        list(admin, "?q=" + enc("lkx" + tok)).andExpect(jsonPath("$.data.length()").value(0)); // _ không khớp ký tự bất kỳ
        list(admin, "?q=" + enc("lk%" + tok)).andExpect(jsonPath("$.data.length()").value(0)); // % không khớp chuỗi bất kỳ
        list(admin, "?q=" + enc("%")).andExpect(status().isOk());
        list(admin, "?q=" + enc("!' or 1=1 --")).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void limitAndCursorBoundaries() throws Exception {
        var admin = withRole("ADMIN");
        for (int i = 0; i < 3; i++) {
            register(newEmail(), PASSWORD);
        }
        list(admin, "?limit=-1").andExpect(status().isBadRequest());
        list(admin, "?limit=0").andExpect(status().isBadRequest());
        list(admin, "?limit=abc").andExpect(status().isBadRequest());
        list(admin, "?limit=101").andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.lessThanOrEqualTo(100)));
        list(admin, "?cursor=" + enc("%%%")).andExpect(status().isBadRequest());
        list(admin, "?cursor=zzz").andExpect(status().isBadRequest());
        String negative = Base64.getUrlEncoder().withoutPadding().encodeToString("-5".getBytes(StandardCharsets.UTF_8));
        list(admin, "?cursor=" + negative).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        // trang 2 nối tiếp trang 1, không trùng
        var p1 = json.readTree(list(admin, "?limit=2").andReturn().getResponse().getContentAsString());
        var p2 = json.readTree(list(admin, "?limit=2&cursor=" + p1.get("nextCursor").asText()).andReturn().getResponse().getContentAsString());
        assertThat(p2.at("/data/0/id").asLong()).isLessThan(p1.at("/data/1/id").asLong());
    }

    @Test
    void listResponseDoesNotLeakSensitiveFields() throws Exception {
        var admin = withRole("ADMIN");
        var s = register(newEmail(), PASSWORD);
        String body = list(admin, "?q=" + s.email()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContainIgnoringCase("password").doesNotContainIgnoringCase("hash").doesNotContain("refresh");
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
