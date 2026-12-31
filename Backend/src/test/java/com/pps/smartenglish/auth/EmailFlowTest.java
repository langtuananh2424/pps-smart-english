package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EmailFlowTest extends ApiTestBase {

    private static final String PASSWORD = "mat-khau-1";

    private boolean verified(long id) {
        return count("select count(*) from users where id = ? and email_verified_at is not null", id) == 1;
    }

    @Test
    void verifyEmailWorksOnceOnly() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        String token = verificationTokenFor(a.email());
        assertThat(verified(a.id())).isFalse();

        post("/api/auth/verify-email", Map.of("token", token), newIp()).andExpect(status().isNoContent());
        assertThat(verified(a.id())).isTrue();
        post("/api/auth/verify-email", Map.of("token", token), newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_token"));
    }

    @Test
    void verifyEmailRejectsUnknownAndExpiredTokens() throws Exception {
        post("/api/auth/verify-email", Map.of("token", "khong-ton-tai"), newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_token"));
        Account a = register(newEmail(), PASSWORD);
        String token = verificationTokenFor(a.email());
        expireTokens("email_tokens", a.id());
        post("/api/auth/verify-email", Map.of("token", token), newIp()).andExpect(status().isBadRequest());
        assertThat(verified(a.id())).isFalse();
    }

    @Test
    void resendIsLimitedToThreePerHourAndSkippedWhenVerified() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        for (int i = 0; i < 3; i++) {
            sendAuthed("/api/auth/resend-verification", a).andExpect(status().isNoContent());
        }
        sendAuthed("/api/auth/resend-verification", a).andExpect(status().isTooManyRequests());

        Account b = register(newEmail(), PASSWORD);
        post("/api/auth/verify-email", Map.of("token", verificationTokenFor(b.email())), newIp());
        sendAuthed("/api/auth/resend-verification", b).andExpect(status().isNoContent());
        verify(sender, org.mockito.Mockito.times(1)).send(eq(b.email()), anyString(), contains("verify-email")); // chỉ thư lúc đăng ký
    }

    @Test
    void forgotPasswordAlwaysAcceptedAndMailsOnlyExistingAccounts() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        post("/api/auth/forgot-password", Map.of("email", a.email()), newIp()).andExpect(status().isAccepted());
        assertThat(resetTokenFor(a.email())).isNotBlank();

        String unknown = newEmail();
        post("/api/auth/forgot-password", Map.of("email", unknown), newIp()).andExpect(status().isAccepted());
        verify(sender, never()).send(eq(unknown), anyString(), anyString());

        // D-208: nhận cả tên đăng nhập; chuỗi lạ cũng 202 để không lộ tài khoản nào tồn tại
        post("/api/auth/forgot-password", Map.of("identifier", "khong-hop-le"), newIp()).andExpect(status().isAccepted());
        post("/api/auth/forgot-password", Map.of("identifier", " "), newIp()).andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordByUsernameMailsTheAccountEmail() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        post("/api/auth/forgot-password", Map.of("identifier", usernameFor(a.email()).toUpperCase()), newIp())
                .andExpect(status().isAccepted());
        assertThat(resetTokenFor(a.email())).isNotBlank();
    }

    @Test
    void accountWithoutEmailGetsNoMailAndCannotResendVerification() throws Exception {
        String username = newUsername();
        String body = post("/api/auth/register", Map.of("username", username, "password", PASSWORD, "displayName", "Không email",
                "dateOfBirth", "2000-01-01", "termsAccepted", true), newIp())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token = json.readTree(body).get("accessToken").asText();
        long id = json.readTree(body).at("/user/id").asLong();

        post("/api/auth/forgot-password", Map.of("identifier", username), newIp()).andExpect(status().isAccepted());
        assertThat(count("select count(*) from email_tokens where user_id = ?", id)).isZero();
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/resend-verification"), token)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("no_email"));
    }

    @Test
    void forgotPasswordOverLimitStaysAcceptedButSendsNothing() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        for (int i = 0; i < 5; i++) {
            post("/api/auth/forgot-password", Map.of("email", a.email()), newIp()).andExpect(status().isAccepted());
        }
        verify(sender, org.mockito.Mockito.timeout(2000).times(3)).send(eq(a.email()), anyString(), contains("reset-password"));
    }

    /** D-271: cả trường chung một địa chỉ mạng; một người bấm quá lượt của mình không ăn vào lượt của người khác. */
    @Test
    void forgotPasswordAllowsThirtyAccountsPerNetworkEachHour() throws Exception {
        String ip = newIp();
        String tag = "wifi" + System.nanoTime() + "x";
        jdbc.update("insert into users (username, email) select ? || g, ? || g || '@example.com' from generate_series(1, 31) g", tag, tag);
        for (int i = 0; i < 10; i++) {
            post("/api/auth/forgot-password", Map.of("identifier", tag + 1), ip).andExpect(status().isAccepted());
        }
        for (int i = 2; i <= 31; i++) {
            post("/api/auth/forgot-password", Map.of("identifier", tag + i), ip).andExpect(status().isAccepted());
        }
        String sent = "select count(*) from email_tokens t join users u on u.id = t.user_id where t.purpose = 'RESET' and u.username ";
        assertThat(count(sent + "= ?", tag + 1)).isEqualTo(3);
        assertThat(count(sent + "like ?", tag + "%")).isEqualTo(30); // 3 thư của người đầu + 27 người kế tiếp
        post("/api/auth/forgot-password", Map.of("identifier", tag + 31), newIp()).andExpect(status().isAccepted());
        assertThat(count(sent + "= ?", tag + 31)).isEqualTo(1); // mạng khác không bị ảnh hưởng
    }

    @Test
    void resetPasswordChangesPasswordRevokesSessionsVerifiesEmailAndIsSingleUse() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        post("/api/auth/forgot-password", Map.of("email", a.email()), newIp());
        String token = resetTokenFor(a.email());

        post("/api/auth/reset-password", Map.of("token", token, "newPassword", "mat-khau-moi-2"), newIp())
                .andExpect(status().isNoContent());

        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", a.id())).isZero();
        assertThat(verified(a.id())).isTrue();
        post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", a.refreshToken()))
                .andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", a.email(), "password", "mat-khau-moi-2"), newIp()).andExpect(status().isOk());
        post("/api/auth/login", Map.of("identifier", a.email(), "password", PASSWORD), newIp()).andExpect(status().isUnauthorized());
        post("/api/auth/reset-password", Map.of("token", token, "newPassword", "mat-khau-moi-3"), newIp())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("invalid_token"));
    }

    @Test
    void resetPasswordRejectsExpiredTokenAndWeakPasswordWithoutBurningToken() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        post("/api/auth/forgot-password", Map.of("email", a.email()), newIp());
        String token = resetTokenFor(a.email());

        post("/api/auth/reset-password", Map.of("token", token, "newPassword", "ngan"), newIp()).andExpect(status().isBadRequest());
        expireTokens("email_tokens", a.id());
        post("/api/auth/reset-password", Map.of("token", token, "newPassword", "mat-khau-moi-2"), newIp())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("invalid_token"));
    }

    private org.springframework.test.web.servlet.ResultActions sendAuthed(String url, Account a) throws Exception {
        return send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url), a.accessToken());
    }
}
