package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import com.pps.smartenglish.support.MutableClockConfig;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Tester FR-AUTH-01 (D-129): biên tuổi 18 theo giờ VN, 29/02, gọi API thẳng với tick sai nhóm tuổi. */
@Import(MutableClockConfig.class)
class ConsentBoundaryTesterTest extends ApiTestBase {

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private Map<String, Object> body(String dob, Boolean terms, Boolean guardian) {
        String email = newEmail();
        var m = new HashMap<String, Object>(Map.of("username", usernameFor(email), "email", email, "password", "mat-khau-1", "displayName", "A", "dateOfBirth", dob));
        if (terms != null) m.put("termsAccepted", terms);
        if (guardian != null) m.put("guardianConsent", guardian);
        return m;
    }

    private String version(Map<String, Object> b) {
        return jdbc.queryForObject("select terms_version from users where email = ?", String.class, b.get("email"));
    }

    @Test
    void minorCannotPassWithTermsAcceptedInsteadOfGuardianConsent() throws Exception {
        clock.set(Instant.parse("2026-06-15T03:00:00Z"));
        var b = body("2010-06-15", true, null);
        post("/api/auth/register", b, newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.guardianConsent").exists());
        assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, b.get("email"))).isZero();
    }

    @Test
    void eighteenthBirthdayUsesVietnamDateNotUtc() throws Exception {
        clock.set(Instant.parse("2026-11-30T17:30:00Z")); // 01/12/2026 00:30 giờ VN, UTC vẫn 30/11
        var adult = body("2008-12-01", true, null);
        post("/api/auth/register", adult, newIp()).andExpect(status().isCreated());
        assertThat(version(adult)).isEqualTo("adult-1");
        var dayBefore = body("2008-12-02", true, null); // còn một ngày nữa mới đủ 18
        post("/api/auth/register", dayBefore, newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.guardianConsent").exists());
    }

    @Test
    void bornOnFeb29IsMinorOnFeb28AndAdultOnMar1() throws Exception {
        clock.set(Instant.parse("2026-02-28T03:00:00Z"));
        var feb28 = body("2008-02-29", true, null);
        post("/api/auth/register", feb28, newIp()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.guardianConsent").exists());
        var minor = body("2008-02-29", null, true);
        post("/api/auth/register", minor, newIp()).andExpect(status().isCreated());
        assertThat(version(minor)).isEqualTo("minor-1");

        clock.set(Instant.parse("2026-03-01T03:00:00Z"));
        var adult = body("2008-02-29", true, null);
        post("/api/auth/register", adult, newIp()).andExpect(status().isCreated());
        assertThat(version(adult)).isEqualTo("adult-1");
    }

    @Test
    void impossibleDateIsClientErrorNotServerError() throws Exception {
        clock.set(Instant.parse("2026-06-15T03:00:00Z"));
        for (String bad : new String[] {"2007-02-29", "2000-13-01", "15/06/2000", ""}) {
            var b = body(bad, true, null);
            post("/api/auth/register", b, newIp()).andExpect(status().isBadRequest());
            assertThat(jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, b.get("email"))).isZero();
        }
    }
}
