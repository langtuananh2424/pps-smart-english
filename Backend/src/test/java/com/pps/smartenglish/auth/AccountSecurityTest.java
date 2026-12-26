package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** SEC-02 (trần theo tài khoản, báo thời gian chờ), SEC-09 (đăng xuất mọi thiết bị), HV-ACC-02 (đổi mật khẩu). */
class AccountSecurityTest extends ApiTestBase {

    private static final String PASSWORD = "mat-khau-1";
    private static final String NEW_PASSWORD = "mat-khau-moi-2";

    private int activeSessions(long userId) {
        return count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", userId);
    }

    private org.springframework.test.web.servlet.ResultActions changePassword(Account a, String current, String next)
            throws Exception {
        return send(MockMvcRequestBuilders.post("/api/auth/password").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("currentPassword", current, "newPassword", next)))
                .header("X-Real-IP", newIp()), a.accessToken());
    }

    @Test
    void wrongPasswordsFromManyIpsHitTheAccountCapAndReportTheWait() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);
        for (int i = 0; i < 20; i++) { // mỗi lần một IP khác: trần theo (email, IP) không chạm tới
            post("/api/auth/login", Map.of("identifier", email, "password", "sai-" + i), newIp())
                    .andExpect(status().isUnauthorized());
        }
        post("/api/auth/login", Map.of("identifier", email, "password", PASSWORD), newIp())
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error.code").value("rate_limited"))
                .andExpect(jsonPath("$.error.details.retryAfterSeconds").isNumber());
        // Tài khoản khác không bị ảnh hưởng.
        String other = newEmail();
        register(other, PASSWORD);
        post("/api/auth/login", Map.of("identifier", other, "password", PASSWORD), newIp()).andExpect(status().isOk());
    }

    @Test
    void resetPasswordClearsTheAccountCap() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);
        for (int i = 0; i < 20; i++) {
            post("/api/auth/login", Map.of("identifier", email, "password", "sai-" + i), newIp());
        }
        post("/api/auth/forgot-password", Map.of("email", email), newIp()).andExpect(status().isAccepted());
        post("/api/auth/reset-password", Map.of("token", resetTokenFor(email), "newPassword", NEW_PASSWORD), newIp())
                .andExpect(status().isNoContent());
        post("/api/auth/login", Map.of("identifier", email, "password", NEW_PASSWORD), newIp()).andExpect(status().isOk());
    }

    @Test
    void successfulLoginClearsTheAccountCounter() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 15; i++) {
                post("/api/auth/login", Map.of("identifier", email, "password", "sai-" + i), newIp())
                        .andExpect(status().isUnauthorized());
            }
            post("/api/auth/login", Map.of("identifier", email, "password", PASSWORD), newIp()).andExpect(status().isOk());
        }
    }

    @Test
    void sessionListMarksTheCallingDevice() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        login(a.email(), PASSWORD);
        mvc.perform(get("/api/auth/sessions").header("Authorization", "Bearer " + a.accessToken())
                        .cookie(new Cookie("refresh_token", a.refreshToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.current == true)]", hasSize(1)));
    }

    @Test
    void revokeAllLogsOutEveryDeviceAndClearsTheCookie() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        Account b = login(a.email(), PASSWORD);
        var res = send(MockMvcRequestBuilders.post("/api/auth/sessions/revoke-all"), a.accessToken())
                .andExpect(status().isNoContent()).andReturn().getResponse();
        assertThat(res.getCookie("refresh_token").getMaxAge()).isZero();
        assertThat(activeSessions(a.id())).isZero();
        post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", b.refreshToken()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordRevokesOtherDevicesAndKeepsThisOne() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        Account other = login(a.email(), PASSWORD);
        var res = changePassword(a, PASSWORD, NEW_PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty()).andReturn().getResponse();
        String fresh = res.getCookie("refresh_token").getValue();

        assertThat(activeSessions(a.id())).isEqualTo(1);
        post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", other.refreshToken()))
                .andExpect(status().isUnauthorized());
        post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", fresh)).andExpect(status().isOk());
        post("/api/auth/login", Map.of("identifier", a.email(), "password", PASSWORD), newIp())
                .andExpect(status().isUnauthorized());
        login(a.email(), NEW_PASSWORD);
    }

    @Test
    void changePasswordRejectsWrongCurrentSameOrShortPassword() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        changePassword(a, "khong-dung", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.currentPassword").exists());
        changePassword(a, PASSWORD, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.newPassword").exists());
        changePassword(a, PASSWORD, "ngan").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.newPassword").exists());
        assertThat(activeSessions(a.id())).isEqualTo(1);
    }

    @Test
    void changePasswordIsCappedAgainstGuessing() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        for (int i = 0; i < 5; i++) {
            changePassword(a, "sai-" + i, NEW_PASSWORD).andExpect(status().isBadRequest());
        }
        changePassword(a, PASSWORD, NEW_PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void googleOnlyAccountGetsAClearMessage() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        jdbc.update("update users set password_hash = null where id = ?", a.id());
        changePassword(a, PASSWORD, NEW_PASSWORD).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("no_password"));
    }
}
