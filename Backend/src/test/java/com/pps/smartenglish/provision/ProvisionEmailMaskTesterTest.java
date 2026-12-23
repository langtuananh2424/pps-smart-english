package com.pps.smartenglish.provision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Danh sách chỉ trả email đã che: file chỉ có tên đăng nhập không được làm lộ email đầy đủ của tài khoản có sẵn. */
class ProvisionEmailMaskTesterTest extends ProvisionTestBase {

    @Test
    void usernameOnlyRowDoesNotRevealTheExistingEmail() throws Exception {
        var student = register(newEmail(), PASSWORD);
        var body = batch(course("SELF_PACED"), null, "INVITE", null, List.of(row(2, usernameFor(student.email()), null, "An", null)));
        String res = postJson(BASE + "/check", body, withRole("TRAINING_MANAGER").accessToken())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(res).at("/rows/0/status").asText()).isEqualTo("EXISTING");
        assertThat(res).doesNotContain(student.email());
    }
}
