package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** D-208: đăng ký bằng tên đăng nhập, email không bắt buộc; đăng nhập bằng tên đăng nhập hoặc email. */
class UsernameLoginTest extends ApiTestBase {

    private static final String PASSWORD = "mat-khau-1";

    private Map<String, Object> body(String username, String email) {
        Map<String, Object> m = new HashMap<>(Map.of("username", username, "password", PASSWORD, "displayName", "An",
                "dateOfBirth", "2000-01-01", "termsAccepted", true));
        if (email != null) {
            m.put("email", email);
        }
        return m;
    }

    @Test
    void registersWithoutEmailAndLogsInByUsername() throws Exception {
        String username = newUsername();
        post("/api/auth/register", body(username, ""), newIp()).andExpect(status().isCreated());

        assertThat(count("select count(*) from users where username = ? and email is null", username)).isEqualTo(1);
        assertThat(count("select count(*) from email_tokens t join users u on u.id = t.user_id where u.username = ?", username)).isZero();
        var a = login(" " + username.toUpperCase() + " ", PASSWORD);
        send(get("/api/me"), a.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.emailVerified").value(false));
    }

    @Test
    void logsInByUsernameOrEmail() throws Exception {
        String email = newEmail();
        register(email, PASSWORD);
        login(usernameFor(email), PASSWORD);
        login(email, PASSWORD);
        post("/api/auth/login", Map.of("identifier", usernameFor(email), "password", "sai-mat-khau"), newIp())
                .andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", newUsername(), "password", PASSWORD), newIp())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usernameTakenIsConflictOnUsernameField() throws Exception {
        String username = newUsername();
        post("/api/auth/register", body(username, null), newIp()).andExpect(status().isCreated());
        post("/api/auth/register", body(username.toUpperCase(), newEmail()), newIp())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.details.username", notNullValue()));
    }

    @Test
    void invalidUsernamesAreRejected() throws Exception {
        for (String bad : new String[] {"ab", "co@email.com", "quản.trị", "deleted-1", "_abc", "a".repeat(31), "có dấu cách"}) {
            post("/api/auth/register", body(bad, null), newIp()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.details.username", notNullValue()));
        }
    }

    @Test
    void wrongPasswordsCountPerAccountWhicheverIdentifierIsUsed() throws Exception {
        // đổi qua lại tên đăng nhập và email không được nhân đôi số lần thử
        String email = newEmail();
        register(email, PASSWORD);
        for (int i = 0; i < 20; i++) {
            String id = i % 2 == 0 ? email : usernameFor(email);
            post("/api/auth/login", Map.of("identifier", id, "password", "sai-" + i), newIp()).andExpect(status().isUnauthorized());
        }
        post("/api/auth/login", Map.of("identifier", usernameFor(email), "password", PASSWORD), newIp())
                .andExpect(status().isTooManyRequests());
    }
}
