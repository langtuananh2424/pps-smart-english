package com.pps.smartenglish.provision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** FR-AUTH-04 (D-206): thiết lập lần đầu của tài khoản giáo vụ cấp. */
class AccountSetupApiTest extends ProvisionTestBase {

    private static final String LEARNER_API = "/api/me/courses";

    /** Cấp một học viên bằng mật khẩu tạm, trả [email, mật khẩu tạm]. */
    private String[] provisionTemp(String dob) throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String email = newEmail();
        var res = confirm(batch(course("SELF_PACED"), null, "TEMP_PASSWORD", null, List.of(row(2, email, "Học viên trường", dob))),
                mgr.accessToken());
        String temp = res.at("/rows/0/tempPassword").asText();
        assertThat(temp).hasSize(10).doesNotContain("0", "O", "1", "l", "I");
        return new String[] {email, temp};
    }

    @Test
    void tempPasswordLoginRequiresSetupBeforeLearning() throws Exception {
        String[] cred = provisionTemp("2000-03-04");
        var loginRes = post("/api/auth/login", Map.of("identifier", cred[0], "password", cred[1]), newIp())
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(true));
        String token = json.readTree(loginRes.andReturn().getResponse().getContentAsString()).get("accessToken").asText();

        send(get(LEARNER_API), token).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("account_setup_required"));
        send(get("/api/auth/setup"), token).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(cred[0])).andExpect(jsonPath("$.dateOfBirth").value("2000-03-04"));

        var same = Map.<String, Object>of("newPassword", cred[1], "dateOfBirth", "2000-03-04", "termsAccepted", true);
        postJson("/api/auth/setup", same, token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.newPassword").exists());

        var ok = Map.<String, Object>of("newPassword", "mat-khau-moi-1", "dateOfBirth", "2000-03-04", "termsAccepted", true);
        var done = body(postJson("/api/auth/setup", ok, token).andExpect(status().isOk()));
        assertThat(done.at("/user/setupRequired").asBoolean()).isFalse();
        send(get(LEARNER_API), done.get("accessToken").asText()).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select terms_version from users where email = ?", String.class, cred[0])).isEqualTo("adult-1");
        login(cred[0], "mat-khau-moi-1");
        post("/api/auth/login", Map.of("identifier", cred[0], "password", cred[1]), newIp()).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTempPasswordCannotLogIn() throws Exception {
        String[] cred = provisionTemp(null);
        jdbc.update("update users set temp_password_expires_at = now() - interval '1 minute' where email = ?", cred[0]);
        post("/api/auth/login", Map.of("identifier", cred[0], "password", cred[1]), newIp())
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("temp_password_expired"));
    }

    @Test
    void minorNeedsGuardianConsentViaInvite() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String email = newEmail();
        confirm(batch(course("SELF_PACED"), null, "INVITE", null, List.of(row(2, email, "Bé An", "05/09/2014"))), mgr.accessToken());
        String token = inviteTokenFor(email);

        post("/api/auth/setup/invite/info", Map.of("token", token), newIp()).andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Bé An")).andExpect(jsonPath("$.dateOfBirth").value("2014-09-05"));
        var noGuardian = Map.<String, Object>of("token", token, "newPassword", "mat-khau-moi-1", "dateOfBirth", "2014-09-05", "termsAccepted", true);
        post("/api/auth/setup/invite", noGuardian, newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.guardianConsent").exists());
        var ok = Map.<String, Object>of("token", token, "newPassword", "mat-khau-moi-1", "dateOfBirth", "2014-09-05", "guardianConsent", true);
        post("/api/auth/setup/invite", ok, newIp()).andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(false));

        assertThat(jdbc.queryForObject("select terms_version from users where email = ?", String.class, email)).isEqualTo("minor-1");
        assertThat(jdbc.queryForObject("select email_verified_at is not null from users where email = ?", Boolean.class, email)).isTrue();
        post("/api/auth/setup/invite", ok, newIp()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("invalid_token"));
    }

    @Test
    void reissueReplacesOldInviteWithTempPassword() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String email = newEmail();
        long c = course("SELF_PACED");
        confirm(batch(c, null, "INVITE", null, List.of(row(2, email, "An", null))), mgr.accessToken());
        String oldToken = inviteTokenFor(email);
        var reissue = batch(c, null, "TEMP_PASSWORD", null, List.of(row(2, email, "An", null)));
        reissue.put("reissuePending", true);
        var res = confirm(reissue, mgr.accessToken());
        assertThat(res.at("/rows/0/status").asText()).isEqualTo("EXISTING");
        String temp = res.at("/rows/0/tempPassword").asText();
        post("/api/auth/setup/invite/info", Map.of("token", oldToken), newIp()).andExpect(status().isBadRequest());
        post("/api/auth/login", Map.of("identifier", email, "password", temp), newIp()).andExpect(status().isOk());
    }

    @Test
    void registeredAccountIsNotPendingAndCannotRunSetup() throws Exception {
        var student = register(newEmail(), PASSWORD);
        var ok = Map.<String, Object>of("newPassword", "mat-khau-moi-1", "dateOfBirth", "2000-01-01", "termsAccepted", true);
        postJson("/api/auth/setup", ok, student.accessToken()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("setup_not_pending"));
        send(get(LEARNER_API), student.accessToken()).andExpect(status().isOk());
    }
}
