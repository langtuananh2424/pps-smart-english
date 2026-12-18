package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tester: UserSummary.roleName trong phiên: cặp code/name nhất quán, có ở refresh, payload cũ giữ nguyên trường, chỉ của chính mình. */
class SessionRoleNameTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    private String nameOf(String code) {
        return jdbc.queryForObject("select name from roles where code = ?", String.class, code);
    }

    private void grant(long userId, String code) {
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", userId, code);
    }

    @Test
    void multiRoleUserGetsNameOfTheSameRoleAsCode() throws Exception {
        var acc = register(newEmail(), PASSWORD);
        grant(acc.id(), "TEACHER");
        grant(acc.id(), "EDITOR");
        post("/api/auth/login", Map.of("identifier", acc.email(), "password", PASSWORD), newIp()).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("EDITOR"))
                .andExpect(jsonPath("$.user.roleName").value(nameOf("EDITOR")));
    }

    @Test
    void refreshAlsoCarriesRoleNameAndKeepsOldFields() throws Exception {
        var acc = register(newEmail(), PASSWORD);
        grant(acc.id(), "SUPPORT");
        var body = post("/api/auth/refresh", Map.of(), newIp(), new Cookie("refresh_token", acc.refreshToken())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode user = json.readTree(body).get("user");
        assertThat(user.get("id").asLong()).isEqualTo(acc.id());
        assertThat(user.get("displayName").asText()).isNotBlank();
        assertThat(user.get("role").asText()).isEqualTo("SUPPORT");
        assertThat(user.get("roleName").asText()).isEqualTo(nameOf("SUPPORT"));
        assertThat(user.has("setupRequired")).isTrue();
        // Không lộ thêm gì ngoài các trường của chính người đăng nhập.
        assertThat(user.properties().stream().map(Map.Entry::getKey).toList())
                .containsExactlyInAnyOrder("id", "displayName", "role", "roleName", "setupRequired");
    }

    @Test
    void roleNameIsOnlyOfTheLoggedInUser() throws Exception {
        var admin = register(newEmail(), PASSWORD);
        grant(admin.id(), "ADMIN");
        var student = register(newEmail(), PASSWORD);
        var body = post("/api/auth/login", Map.of("identifier", student.email(), "password", PASSWORD), newIp()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode user = json.readTree(body).get("user");
        assertThat(user.get("id").asLong()).isEqualTo(student.id());
        assertThat(user.get("role").asText()).isEqualTo("STUDENT");
        assertThat(user.path("roleName").asText()).isNotEqualTo(nameOf("ADMIN"));
    }
}
