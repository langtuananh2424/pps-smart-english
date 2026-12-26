package com.pps.smartenglish.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Cùng một lỗi: tiếng Anh khi không có Accept-Language, tiếng Việt khi client gửi vi. */
class ErrorLocaleApiTest extends ApiTestBase {

    private ResultActions call(MockHttpServletRequestBuilder req, String language) throws Exception {
        if (language != null) {
            req.header(HttpHeaders.ACCEPT_LANGUAGE, language);
        }
        return mvc.perform(req);
    }

    private ResultActions signIn(String identifier, String language) throws Exception {
        return call(MockMvcRequestBuilders.post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", identifier, "password", "sai-mat-khau"))), language);
    }

    @Test
    void businessErrorFollowsAcceptLanguage() throws Exception {
        for (String language : new String[] {null, "fr-FR", "en-US"}) {
            signIn(newEmail(), language).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("unauthenticated"))
                    .andExpect(jsonPath("$.error.message").value("Invalid sign-in details"))
                    .andExpect(jsonPath("$.error.detailCodes").doesNotExist());
        }
        signIn(newEmail(), "vi-VN,vi;q=0.9,en;q=0.8").andExpect(jsonPath("$.error.message").value("Thông tin đăng nhập không hợp lệ"));
    }

    @Test
    void validationErrorsKeepCodeAndAddDetailCodes() throws Exception {
        signIn("", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"))
                .andExpect(jsonPath("$.error.message").value("Some information is invalid"))
                .andExpect(jsonPath("$.error.detailCodes.identifier").value("login_identifier_required"))
                .andExpect(jsonPath("$.error.details.identifier").value("Username or email is required"));
        signIn("", "vi").andExpect(jsonPath("$.error.message").value("Dữ liệu không hợp lệ"))
                .andExpect(jsonPath("$.error.details.identifier").value("Tên đăng nhập hoặc email là bắt buộc"));
    }

    @Test
    void annotationPlaceholdersAreFilled() throws Exception {
        var body = Map.of("username", newUsername(), "password", "ngan", "displayName", "A", "dateOfBirth", "2000-01-01", "termsAccepted", true);
        String content = json.writeValueAsString(body);
        call(MockMvcRequestBuilders.post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(content), "vi").andExpect(jsonPath("$.error.details.password").value("Mật khẩu tối thiểu 8 ký tự"))
                .andExpect(jsonPath("$.error.detailCodes.password").value("password_min"));
        call(MockMvcRequestBuilders.post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(content), null)
                .andExpect(jsonPath("$.error.details.password").value("The password must be at least 8 characters"));
    }

    @Test
    void securityErrorsOutsideTheDispatcherAreTranslated() throws Exception {
        call(get("/api/me"), null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.message").value("Please sign in"));
        call(get("/api/me"), "vi").andExpect(jsonPath("$.error.message").value("Bạn cần đăng nhập"));
        var student = register(newEmail(), "mat-khau-1");
        var forbidden = get("/api/admin/roles").header(HttpHeaders.AUTHORIZATION, "Bearer " + student.accessToken());
        call(forbidden, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.message").value("You do not have permission to do this"));
        call(forbidden, "vi").andExpect(jsonPath("$.error.message").value("Bạn không có quyền thực hiện thao tác này"));
    }
}
