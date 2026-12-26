package com.pps.smartenglish.auth;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Đầu vào của API chưa đăng nhập phải có trần độ dài. */
class AuthInputLimitTest extends ApiTestBase {

    private void rejects(String url, Map<String, ?> body, String field) throws Exception {
        post(url, body, newIp()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details." + field).exists());
    }

    @Test
    void oversizedFieldsAreRejected() throws Exception {
        String huge = "a".repeat(5000);
        rejects("/api/auth/login", Map.of("identifier", huge, "password", "x"), "identifier");
        rejects("/api/auth/login", Map.of("identifier", "someone", "password", huge), "password");
        rejects("/api/auth/oauth/google", Map.of("idToken", huge), "idToken");
        rejects("/api/auth/verify-email", Map.of("token", huge), "token");
        rejects("/api/auth/reset-password", Map.of("token", huge, "newPassword", "password123"), "token");
        rejects("/api/auth/refresh", Map.of("refreshToken", huge), "refreshToken");
    }
}
