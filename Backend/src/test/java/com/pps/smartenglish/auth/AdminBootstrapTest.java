package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.auth.service.AdminBootstrapService;
import com.pps.smartenglish.auth.service.AdminBootstrapService.Outcome;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AdminBootstrapTest extends ApiTestBase {

    private static final String PASSWORD = "admin-pass-0123";

    @Autowired AdminBootstrapService bootstrap;

    private int adminRoles(String email) {
        return count("select count(*) from user_roles ur join roles r on r.id = ur.role_id join users u on u.id = ur.user_id "
                + "where r.code = 'ADMIN' and u.email = ?", email);
    }

    @Test
    void createsVerifiedAdminThatCanLogInAndUseAdminApi() throws Exception {
        String email = newEmail();

        assertThat(bootstrap.ensure("  " + email.toUpperCase() + " ", PASSWORD, "Chủ dự án")).isEqualTo(Outcome.CREATED);

        assertThat(count("select count(*) from users where email = ? and email_verified_at is not null", email)).isEqualTo(1);
        assertThat(count("select count(*) from users where email = ? and password_hash like '$2a$12$%'", email)).isEqualTo(1);
        assertThat(adminRoles(email)).isEqualTo(1);
        var admin = login(email, PASSWORD);
        assertThat(count("select count(*) from user_profiles where user_id = ? and display_name = 'Chủ dự án'", admin.id())).isEqualTo(1);
        send(get("/api/me"), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.emailVerified").value(true));
        send(get("/api/admin/accounts"), admin.accessToken()).andExpect(status().isOk());
    }

    @Test
    void restartNeverOverwritesPassword() throws Exception {
        String email = newEmail();
        bootstrap.ensure(email, PASSWORD, null);

        assertThat(bootstrap.ensure(email, "another-pass-0123", null)).isEqualTo(Outcome.ALREADY_ADMIN);

        login(email, PASSWORD);
        post("/api/auth/login", Map.of("identifier", email, "password", "another-pass-0123"), newIp())
                .andExpect(status().isUnauthorized());
        assertThat(count("select count(*) from users where email = ?", email)).isEqualTo(1);
        assertThat(adminRoles(email)).isEqualTo(1);
    }

    @Test
    void verifiedExistingAccountGetsAdminAndKeepsItsPassword() throws Exception {
        String email = newEmail();
        register(email, "mat-khau-cu-1");
        jdbc.update("update users set email_verified_at = now() where email = ?", email);

        assertThat(bootstrap.ensure(email, PASSWORD, null)).isEqualTo(Outcome.GRANTED);

        assertThat(adminRoles(email)).isEqualTo(1);
        login(email, "mat-khau-cu-1");
        post("/api/auth/login", Map.of("identifier", email, "password", PASSWORD), newIp())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unverifiedExistingAccountIsNotPromoted() throws Exception {
        // ai cũng đăng ký trước được email này; chưa chứng minh sở hữu hộp thư thì không trao quyền admin
        String email = newEmail();
        register(email, "mat-khau-cu-1");

        assertThat(bootstrap.ensure(email, PASSWORD, null)).isEqualTo(Outcome.SKIPPED_UNVERIFIED);

        assertThat(adminRoles(email)).isZero();
    }

    @Test
    void emailWithoutPasswordOnlyPromotesExistingAccount() throws Exception {
        String existing = newEmail();
        bootstrap.ensure(existing, PASSWORD, null);
        assertThat(bootstrap.ensure(existing, "", null)).isEqualTo(Outcome.ALREADY_ADMIN);
        login(existing, PASSWORD);

        String missing = newEmail();
        assertThatThrownBy(() -> bootstrap.ensure(missing, null, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_PASSWORD");
        assertThat(count("select count(*) from users where email = ?", missing)).isZero();
    }

    @Test
    void invalidConfigStopsStartupWithoutLeakingPassword() {
        String email = newEmail();
        for (String bad : List.of("ngan-qua", "ệ".repeat(25), "change-me-admin-1")) {
            assertThatThrownBy(() -> bootstrap.ensure(email, bad, null))
                    .isInstanceOf(IllegalStateException.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(bad));
        }
        assertThatThrownBy(() -> bootstrap.ensure("khong-phai-email", PASSWORD, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
        assertThatThrownBy(() -> bootstrap.ensure(email, PASSWORD, "a".repeat(101)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_DISPLAY_NAME");
        assertThat(count("select count(*) from users where email = ?", email)).isZero();
    }

    @Test
    void concurrentStartsCreateOneAccount() throws Exception {
        String email = newEmail();
        int n = 4;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Outcome>> results = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return bootstrap.ensure(email, PASSWORD, null);
                }));
            }
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> f : results) {
                outcomes.add(f.get(30, TimeUnit.SECONDS));
            }
            assertThat(outcomes).containsOnly(Outcome.CREATED, Outcome.ALREADY_ADMIN);
            assertThat(outcomes).filteredOn(o -> o == Outcome.CREATED).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("select count(*) from users where email = ?", email)).isEqualTo(1);
        assertThat(adminRoles(email)).isEqualTo(1);
        login(email, PASSWORD);
    }
}
