package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.shared.security.LearnerApiInterceptor;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** FR-ADM-04, D-186: mọi API thuộc đúng một khu, và khu Học viên kiểm theo quyền learn.access. */
class LearnAccessZoneTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String LEARNER_API = "/api/me/courses";
    private static final AntPathMatcher ANT = new AntPathMatcher();

    /** Khai báo công khai (permitAll) và khu theo tiền tố trong SecurityConfig. */
    private static final List<String> PUBLIC = List.of(
            "POST /api/auth/register", "POST /api/auth/login", "POST /api/auth/oauth/google", "POST /api/auth/refresh",
            "POST /api/auth/logout", "POST /api/auth/verify-email", "POST /api/auth/forgot-password",
            "POST /api/auth/reset-password", "POST /api/auth/setup/invite", "POST /api/auth/setup/invite/info",
            "GET /api/catalog/courses", "GET /api/catalog/courses/*", "GET /api/lessons/*",
            "GET /api/lessons/*/steps", "POST /api/lessons/*/steps/*/check",
            "GET /api/placement/tests", "GET /api/placement/attempts/*", "POST /api/placement/attempts", "POST /api/placement/attempts/*/submit", "PUT /api/placement/attempts/*/draft",
            "POST /api/placement/links/resolve", "POST /api/placement/resume", "GET /api/placement/attempts/*/speaking",
            "POST /api/placement/attempts/*/steps/*/start", "PUT /api/placement/attempts/*/steps/*/draft",
            "POST /api/placement/attempts/*/steps/*/submit", "POST /api/placement/attempts/*/speaking/finish",
            "POST /api/placement/attempts/*/speaking/defer", "GET /api/placement/attempts/*/listening/*",
            "POST /api/placement/attempts/*/listening/*/play", "PUT /api/placement/attempts/*/listening/*/progress",
            "POST /api/catalog/course-suggestions", "GET /api/products", "GET /api/activation-links/*",
            "GET /api/support/contact", "GET /api/qa/content",
            "POST /api/payments/webhook/*");
    private static final List<String> ZONE_PREFIXES = List.of("/api/admin/", "/api/teaching/");

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping;

    @Test
    void everyApiHandlerBelongsToExactlyOneZone() {
        var orphans = new ArrayList<String>();
        mapping.getHandlerMethods().forEach((info, hm) -> {
            for (String path : info.getPathPatternsCondition().getPatternValues()) {
                if (!path.startsWith("/api")) {
                    continue;
                }
                var methods = info.getMethodsCondition().getMethods().stream().map(RequestMethod::name).toList();
                boolean learner = LearnerApiInterceptor.isLearnerApi(hm);
                boolean authed = LearnerApiInterceptor.isAuthenticatedApi(hm);
                boolean fixed = ZONE_PREFIXES.stream().anyMatch(path::startsWith)
                        || methods.stream().allMatch(m -> PUBLIC.stream().anyMatch(p -> matches(p, m, path)));
                int zones = (learner ? 1 : 0) + (authed ? 1 : 0) + (fixed ? 1 : 0);
                // Mẫu công khai đi kèm annotation ở method khác của cùng lớp là hợp lệ; chỉ cấm trùng hai annotation.
                if (zones == 0 || (learner && authed)) {
                    orphans.add(methods + " " + path + " -> " + hm.getBeanType().getSimpleName() + "#" + hm.getMethod().getName());
                }
            }
        });
        assertTrue(orphans.isEmpty(), "Handler chưa xếp khu hoặc gắn hai khu: " + orphans);
    }

    private static boolean matches(String rule, String method, String path) {
        var parts = rule.split(" ");
        return parts[0].equals(method) && ANT.match(parts[1], path);
    }

    private Account teacherOnly() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("delete from user_roles where user_id = ?", u.id());
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", u.id());
        return login(u.email(), PASSWORD);
    }

    @Test
    void teacherWithoutLearnAccessIsRejectedFromLearnerApiButNotSharedApi() throws Exception {
        var teacher = teacherOnly();
        send(get(LEARNER_API), teacher.accessToken()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("forbidden"));
        send(get("/api/grammar-elements"), teacher.accessToken()).andExpect(status().isOk());
        send(get("/api/me/permissions"), teacher.accessToken()).andExpect(status().isOk());
    }

    @Test
    void studentReachesLearnerApi() throws Exception {
        var student = register(newEmail(), PASSWORD);
        send(get(LEARNER_API), student.accessToken()).andExpect(status().isOk());
    }

    @Test
    void deniedOverrideRemovesLearnAccessFromOneUserOnly() throws Exception {
        var admin = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", admin.id());
        var adminLogin = login(admin.email(), PASSWORD);
        var student = register(newEmail(), PASSWORD);
        var other = register(newEmail(), PASSWORD);

        send(put("/api/admin/users/" + student.id() + "/permissions/learn.access")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("effect", "REVOKE"))),
                adminLogin.accessToken()).andExpect(status().isOk());
        send(get(LEARNER_API), student.accessToken()).andExpect(status().isForbidden());
        send(get(LEARNER_API), other.accessToken()).andExpect(status().isOk());
    }
}
