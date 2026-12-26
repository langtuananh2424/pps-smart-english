package com.pps.smartenglish.classroom;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** GET /api/admin/users/{id}/account trả email đầy đủ nên chỉ người có user.lock gọi được. */
class AccountViewTesterTest extends ClassTestBase {

    @Test
    void onlyAccountManagersCanReadTheFullEmail() throws Exception {
        var s = register(newEmail(), PASSWORD);
        String url = "/api/admin/users/" + s.id() + "/account";
        mvc.perform(MockMvcRequestBuilders.get(url)).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, url, s.accessToken(), null).andExpect(status().isForbidden());
        for (String role : new String[] {"TEACHER", "ASSISTANT", "SUPPORT", "TRAINING_MANAGER"}) {
            call(HttpMethod.GET, url, withRole(role).accessToken(), null).andExpect(status().isForbidden());
        }
        var admin = withRole("ADMIN");
        call(HttpMethod.GET, url, admin.accessToken(), null).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(s.email()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        for (String id : new String[] {"999999999", "abc"}) {
            call(HttpMethod.GET, "/api/admin/users/" + id + "/account", admin.accessToken(), null).andExpect(status().isNotFound());
        }
    }
}
