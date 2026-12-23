package com.pps.smartenglish.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.pps.smartenglish.support.ApiTestBase;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-AUTH-02: có cookie refresh thì endpoint mở phiên không trả token trong body, dù gắn X-Client: mobile. */
class RefreshBodyBypassTesterTest extends ApiTestBase {

    private static final String PASSWORD = "mat-khau-1";

    private MockHttpServletResponse asMobile(String url, Object body, String cookie, String accessToken) throws Exception {
        var req = MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .header("X-Real-IP", newIp()).header("X-Client", "mobile").cookie(new Cookie("refresh_token", cookie));
        if (accessToken != null) {
            req.header("Authorization", "Bearer " + accessToken);
        }
        return mvc.perform(req).andReturn().getResponse();
    }

    private void onlyCookie(MockHttpServletResponse res, int status) throws Exception {
        assertThat(res.getStatus()).as(res.getContentAsString()).isEqualTo(status);
        assertThat(json.readTree(res.getContentAsString()).has("refreshToken")).isFalse();
        assertThat(res.getCookie("refresh_token").isHttpOnly()).isTrue();
    }

    @Test
    void sessionOpeningEndpointsNeverPutTheTokenInTheBodyWhenTheCookieIsPresent() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        for (String cookie : List.of(a.refreshToken(), "rac", "")) {
            onlyCookie(asMobile("/api/auth/login", Map.of("identifier", a.email(), "password", PASSWORD), cookie, null), 200);
        }
        onlyCookie(asMobile("/api/auth/register", Map.of("username", newUsername(), "password", PASSWORD, "displayName", "A",
                "dateOfBirth", "2000-01-01", "termsAccepted", true), a.refreshToken(), null), 201);
        onlyCookie(asMobile("/api/auth/password", Map.of("currentPassword", PASSWORD, "newPassword", "mat-khau-2"), a.refreshToken(), a.accessToken()), 200);
    }

    /** Cookie rác kèm token thật trong body: cookie vẫn được ưu tiên nên không mở phiên. */
    @Test
    void bodyTokenDoesNotOverrideTheCookie() throws Exception {
        Account a = register(newEmail(), PASSWORD);
        var res = asMobile("/api/auth/refresh", Map.of("refreshToken", a.refreshToken()), "rac", null);
        assertThat(res.getStatus()).isEqualTo(401);
    }
}
