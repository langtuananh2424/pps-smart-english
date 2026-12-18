package com.pps.smartenglish.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-ADM-04, D-234: tạo tài khoản nhân sự kèm vai trò. */
class StaffCreateTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions create(Account by, Map<String, Object> fields) throws Exception {
        var body = new HashMap<String, Object>(Map.of("displayName", "Cô Lan", "username", newUsername(),
                "roleCodes", List.of("TEACHER"), "reason", "Nhân sự mới"));
        body.putAll(fields);
        return send(MockMvcRequestBuilders.post("/api/admin/users").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), by.accessToken());
    }

    @Test
    void createsStaffWithRolesAndOneTimePassword() throws Exception {
        var admin = withRole("ADMIN");
        String username = newUsername();
        String email = newEmail();
        var res = create(admin, Map.of("username", username.toUpperCase(), "email", email.toUpperCase(), "roleCodes", List.of("TEACHER", "EDITOR")))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.username").value(username));
        var node = json.readTree(res.andReturn().getResponse().getContentAsString());
        long id = node.get("id").asLong();
        String password = node.get("password").asText();

        post("/api/auth/login", Map.of("identifier", username, "password", password), newIp()).andExpect(status().isOk());
        assertThat(count("select count(*) from user_roles where user_id = ? and granted_by = ?", id, admin.id())).isEqualTo(2);
        assertThat(count("select count(*) from user_roles ur join roles r on r.id = ur.role_id where ur.user_id = ? and r.code = 'STUDENT'", id)).isZero();
        assertThat(count("select count(*) from email_tokens where user_id = ? and used_at is null", id)).isEqualTo(1);
        assertThat(count("select count(*) from audit_logs where action = 'CREATE' and target_type = 'USER' and target_id = ? and reason = 'Nhân sự mới'",
                String.valueOf(id))).isEqualTo(1);
        assertThat(count("select count(*) from audit_logs where target_id = ? and cast(after_value as varchar) like ?", String.valueOf(id), "%" + password + "%")).isZero();
        send(get("/api/admin/users?q=" + username), admin.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].displayName").value("Cô Lan")).andExpect(jsonPath("$.data[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data[0].roles").value(hasItem("EDITOR")));
    }

    @Test
    void rejectsTakenNamesBadRolesAndMissingFields() throws Exception {
        var admin = withRole("ADMIN");
        String username = newUsername();
        create(admin, Map.of("username", username)).andExpect(status().isCreated());
        create(admin, Map.of("username", username)).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.username").exists());
        create(admin, Map.of("email", admin.email())).andExpect(status().isConflict()).andExpect(jsonPath("$.error.details.email").exists());
        for (var roles : List.of(List.of(), List.of("STUDENT"), List.of("KHONG_CO"))) {
            create(admin, Map.of("roleCodes", roles)).andExpect(status().isBadRequest());
        }
        create(admin, Map.of("reason", " ")).andExpect(status().isBadRequest());
        create(admin, Map.of("displayName", " ")).andExpect(status().isBadRequest());
        create(admin, Map.of("username", "a b")).andExpect(status().isBadRequest());
    }

    @Test
    void needsRbacManage() throws Exception {
        create(withRole("TRAINING_MANAGER"), Map.of()).andExpect(status().isForbidden());
        create(register(newEmail(), PASSWORD), Map.of()).andExpect(status().isForbidden());
    }
}
