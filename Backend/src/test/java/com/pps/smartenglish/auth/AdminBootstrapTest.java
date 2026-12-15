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

    private int adminRoles(String username) {
        return count("select count(*) from user_roles ur join roles r on r.id = ur.role_id join users u on u.id = ur.user_id "
                + "where r.code = 'ADMIN' and u.username = ?", username);
    }

    @Test
    void createsAdminWithoutEmailThatCanLogInByUsername() throws Exception {
        String username = newUsername();

        assertThat(bootstrap.ensure("  " + username.toUpperCase() + " ", "", PASSWORD, "Chủ dự án")).isEqualTo(Outcome.CREATED);

        assertThat(count("select count(*) from users where username = ? and email is null and email_verified_at is null", username))
                .isEqualTo(1);
        assertThat(count("select count(*) from users where username = ? and password_hash like '$2a$12$%'", username)).isEqualTo(1);
        assertThat(adminRoles(username)).isEqualTo(1);
        var admin = login(username, PASSWORD);
        assertThat(count("select count(*) from user_profiles where user_id = ? and display_name = 'Chủ dự án'", admin.id())).isEqualTo(1);
        send(get("/api/me"), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.emailVerified").value(false));
        send(get("/api/admin/accounts"), admin.accessToken()).andExpect(status().isOk());
    }

    @Test
    void optionalEmailIsStoredAsVerifiedAndAlsoLogsIn() throws Exception {
        String username = newUsername();
        String email = newEmail();

        assertThat(bootstrap.ensure(username, email.toUpperCase(), PASSWORD, null)).isEqualTo(Outcome.CREATED);

        assertThat(count("select count(*) from users where username = ? and email = ? and email_verified_at is not null", username, email))
                .isEqualTo(1);
        login(email, PASSWORD);
    }

    @Test
    void restartNeverOverwritesPassword() throws Exception {
        String username = newUsername();
        bootstrap.ensure(username, null, PASSWORD, null);

        assertThat(bootstrap.ensure(username, null, "another-pass-0123", null)).isEqualTo(Outcome.ALREADY_ADMIN);

        login(username, PASSWORD);
        post("/api/auth/login", Map.of("identifier", username, "password", "another-pass-0123"), newIp())
                .andExpect(status().isUnauthorized());
        assertThat(count("select count(*) from users where username = ?", username)).isEqualTo(1);
        assertThat(adminRoles(username)).isEqualTo(1);
    }

    @Test
    void existingAccountWithMatchingPasswordGetsAdmin() throws Exception {
        String email = newEmail();
        String username = usernameFor(email);
        register(email, "mat-khau-cu-0123");

        assertThat(bootstrap.ensure(username, null, "mat-khau-cu-0123", null)).isEqualTo(Outcome.GRANTED);

        assertThat(adminRoles(username)).isEqualTo(1);
        login(username, "mat-khau-cu-0123");
    }

    @Test
    void existingAccountWithOtherPasswordIsNotPromoted() throws Exception {
        // ai cũng đăng ký trước được tên đăng nhập này; không biết mật khẩu của nó thì không trao quyền admin
        String email = newEmail();
        String username = usernameFor(email);
        register(email, "mat-khau-cu-1");

        assertThat(bootstrap.ensure(username, null, PASSWORD, null)).isEqualTo(Outcome.SKIPPED_UNPROVEN);
        assertThat(bootstrap.ensure(username, null, null, null)).isEqualTo(Outcome.SKIPPED_UNPROVEN);

        assertThat(adminRoles(username)).isZero();
        login(username, "mat-khau-cu-1");
    }

    @Test
    void adminEmailOwnedByAnotherAccountStopsStartup() throws Exception {
        String email = newEmail();
        register(email, "mat-khau-cu-1");
        String username = newUsername();

        assertThatThrownBy(() -> bootstrap.ensure(username, email, PASSWORD, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
        assertThat(count("select count(*) from users where username = ?", username)).isZero();
    }

    @Test
    void usernameWithoutPasswordOnlyConfirmsExistingAdmin() throws Exception {
        String existing = newUsername();
        bootstrap.ensure(existing, null, PASSWORD, null);
        assertThat(bootstrap.ensure(existing, null, "", null)).isEqualTo(Outcome.ALREADY_ADMIN);
        login(existing, PASSWORD);

        String missing = newUsername();
        assertThatThrownBy(() -> bootstrap.ensure(missing, null, null, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_PASSWORD");
        assertThat(count("select count(*) from users where username = ?", missing)).isZero();
    }

    @Test
    void invalidConfigStopsStartupWithoutLeakingPassword() {
        String username = newUsername();
        for (String bad : List.of("ngan-qua", "ệ".repeat(25), "change-me-admin-1")) {
            assertThatThrownBy(() -> bootstrap.ensure(username, null, bad, null))
                    .isInstanceOf(IllegalStateException.class)
                    .satisfies(e -> assertThat(e.getMessage()).doesNotContain(bad));
        }
        for (String badName : List.of("ab", "admin@example.com", "quản.trị", "deleted-1", "_admin")) {
            assertThatThrownBy(() -> bootstrap.ensure(badName, null, PASSWORD, null))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_USERNAME");
        }
        assertThatThrownBy(() -> bootstrap.ensure(username, "khong-phai-email", PASSWORD, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_EMAIL");
        assertThatThrownBy(() -> bootstrap.ensure(username, null, PASSWORD, "a".repeat(101)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMIN_DISPLAY_NAME");
        assertThat(count("select count(*) from users where username = ?", username)).isZero();
    }

    @Test
    void concurrentStartsCreateOneAccount() throws Exception {
        String username = newUsername();
        int n = 4;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Outcome>> results = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return bootstrap.ensure(username, null, PASSWORD, null);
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
        assertThat(count("select count(*) from users where username = ?", username)).isEqualTo(1);
        assertThat(adminRoles(username)).isEqualTo(1);
        login(username, PASSWORD);
    }
}
