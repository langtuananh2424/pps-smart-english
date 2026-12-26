package com.pps.smartenglish.shared.security;

import com.pps.smartenglish.auth.service.PermissionGuard;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_POST = {
        "/api/auth/register", "/api/auth/login", "/api/auth/oauth/google", "/api/auth/refresh",
        "/api/auth/logout", "/api/auth/verify-email", "/api/auth/forgot-password", "/api/auth/reset-password",
        "/api/auth/setup/invite", "/api/auth/setup/invite/info"
    };

    /** Đăng nhập/refresh... không cần token: token cũ hoặc của tài khoản vừa bị khóa không được làm hỏng các luồng này. */
    private static BearerTokenResolver publicPostsIgnoreBearer() {
        var delegate = new DefaultBearerTokenResolver();
        return req -> "POST".equals(req.getMethod()) && List.of(PUBLIC_POST).contains(req.getRequestURI()) ? null : delegate.resolve(req);
    }

    @Bean
    PasswordEncoder passwordEncoder(@Value("${app.security.bcrypt-strength:12}") int strength) {
        return new BCryptPasswordEncoder(strength); // NFR-SEC-01: 12; chỉ test đặt thấp để chạy nhanh
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtDecoder decoder, SecurityErrorHandlers errors, PermissionGuard guard,
                                   JdbcTemplate jdbc)
            throws Exception {
        // CSRF tắt: xác thực bằng Bearer; cookie refresh là SameSite=Strict và chỉ gửi tới /api/auth.
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // SSE: request gốc đã xác thực; lần dispatch ASYNC chỉ để ghi nốt phản hồi, không có JWT để kiểm lại
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/catalog/courses", "/api/catalog/courses/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/lessons/*").permitAll() // FR-LMS-02: bài học thử cho khách
                        .requestMatchers(HttpMethod.GET, "/api/lessons/*/steps").permitAll() // FR-LMS-05, cùng cổng học thử
                        .requestMatchers(HttpMethod.POST, "/api/lessons/*/steps/*/check").permitAll()
                        // FR-TEST-01: khách làm kiểm tra đầu vào; quyền theo token của lượt được kiểm trong PlacementAccess
                        .requestMatchers(HttpMethod.GET, "/api/placement/tests", "/api/placement/attempts/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/placement/attempts", "/api/placement/attempts/*/submit").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/placement/attempts/*/draft").permitAll()
                        // D-262, D-263: link, vào lại bằng mã, chọn ca, xin thi Nói, phần Viết; my-live cần đăng nhập
                        .requestMatchers(HttpMethod.POST, "/api/placement/links/resolve", "/api/placement/resume",
                                "/api/placement/attempts/*/writing/start", "/api/placement/attempts/*/writing/submit").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/placement/attempts/*/sessions", "/api/placement/attempts/*/speaking").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/placement/attempts/*/session",
                                "/api/placement/attempts/*/writing/draft").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/placement/attempts/*/speaking/request").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/placement/attempts/*/speaking/request").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/catalog/course-suggestions").permitAll() // khách làm Q&A
                        .requestMatchers(HttpMethod.GET, "/api/products").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/support/contact").permitAll() // D-128: khách xem Zalo/hotline
                        .requestMatchers(HttpMethod.GET, "/api/qa/content").permitAll() // #130: khách làm Q&A
                        .requestMatchers(HttpMethod.GET, "/api/activation-links/*").permitAll() // xem trước gói trước khi đăng nhập
                        // FR-ADM-04: quyền theo role và override, đọc từ DB mỗi lần gọi. Route không khai báo thì từ chối.
                        .requestMatchers("/api/admin/cms/course-categories/**", "/api/admin/cms/qa/**",
                                "/api/admin/cms/placement/**", "/api/admin/cms/banks/*/band-rules",
                                "/api/admin/cms/courses/*/publish", "/api/admin/cms/courses/*/unpublish",
                                "/api/admin/cms/courses/*/delete-preview", "/api/admin/cms/levels/*/publish",
                                "/api/admin/cms/levels/*/unpublish", "/api/admin/cms/levels/*/delete-preview")
                        .access(guard.require("cms.manage"))
                        .requestMatchers(HttpMethod.POST, "/api/admin/cms/courses", "/api/admin/cms/courses/*/levels")
                        .access(guard.require("cms.manage"))
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/cms/courses/*", "/api/admin/cms/levels/*")
                        .access(guard.require("cms.manage"))
                        .requestMatchers(HttpMethod.DELETE, "/api/admin/cms/courses/*", "/api/admin/cms/levels/*")
                        .access(guard.require("cms.manage"))
                        .requestMatchers(HttpMethod.GET, "/api/admin/cms/courses", "/api/admin/cms/courses/*")
                        .access(guard.requireAny("cms.content", "cms.manage"))
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/cms/topics/*")
                        .access(guard.requireAny("cms.content", "cms.manage"))
                        .requestMatchers("/api/admin/cms/banks/**", "/api/admin/cms/topics/*/banks",
                                "/api/admin/cms/questions/**", "/api/admin/cms/groups/**", "/api/admin/cms/hints/**",
                                "/api/admin/cms/faqs/**", "/api/admin/cms/import/**", "/api/admin/cms/imports/**",
                                "/api/admin/cms/grammar-elements").access(guard.requireAny("cms.content", "cms.manage"))
                        .requestMatchers("/api/admin/cms/**").access(guard.require("cms.content"))
                        .requestMatchers("/api/admin/reports/teaching", "/api/admin/reports/teaching/**").access(guard.require("report.teaching"))
                        .requestMatchers("/api/admin/reports/**").access(guard.require("report.view"))
                        .requestMatchers("/api/admin/activation-links/**").access(guard.require("activation.manage"))
                        .requestMatchers("/api/admin/regrades/**", "/api/admin/questions/**").access(guard.require("regrade.manage"))
                        .requestMatchers("/api/admin/audit-logs/**").access(guard.require("audit.view"))
                        .requestMatchers("/api/admin/orders/**").access(guard.require("order.view"))
                        .requestMatchers(HttpMethod.PUT, "/api/admin/support/settings").access(guard.require("support.configure"))
                        .requestMatchers(HttpMethod.GET, "/api/admin/support/settings").access(guard.requireAny("ticket.manage", "support.configure"))
                        .requestMatchers("/api/admin/support/tickets", "/api/admin/support/tickets/**", "/api/admin/support/students/*/tickets",
                                "/api/admin/support/assignees")
                        .access(guard.require("ticket.manage"))
                        .requestMatchers(HttpMethod.GET, "/api/admin/support/**").access(guard.require("student.view"))
                        .requestMatchers(HttpMethod.POST, "/api/admin/support/**").access(guard.require("student.support"))
                        .requestMatchers("/api/admin/classes", "/api/admin/classes/**").access(guard.require("class.manage"))
                        .requestMatchers("/api/admin/student-accounts/**").access(guard.require("student.provision")) // FR-CLS-08
                        .requestMatchers("/api/admin/ai-weights", "/api/admin/products/**", "/api/admin/products")
                        .access(guard.require("product.manage"))
                        .requestMatchers("/api/admin/accounts", "/api/admin/users/*/lock", "/api/admin/users/*/unlock",
                                "/api/admin/users/*/account", "/api/admin/users/*/reset-password")
                        .access(guard.require("user.lock")) // FR-ADM-07: trước luật users/** của rbac.manage
                        .requestMatchers("/api/admin/roles/**", "/api/admin/permissions", "/api/admin/users/**")
                        .access(guard.require("rbac.manage"))
                        // D-262: các luật riêng đứng trước luật đọc chung của placement
                        .requestMatchers("/api/admin/placement/links/**").access(guard.require("cms.manage"))
                        // D-262: giáo viên chấm sửa được riêng link phòng Nói
                        .requestMatchers(HttpMethod.PATCH, "/api/admin/placement/sessions/*/room")
                        .access(guard.requireAny("cms.manage", "placement.grade"))
                        .requestMatchers(HttpMethod.GET, "/api/admin/placement/sessions/**")
                        .access(guard.requireAny("cms.manage", "placement.grade", "student.view"))
                        .requestMatchers("/api/admin/placement/sessions/**").access(guard.require("cms.manage"))
                        .requestMatchers("/api/admin/placement/grading/**").access(guard.require("placement.grade"))
                        .requestMatchers(HttpMethod.GET, "/api/admin/placement/**").access(guard.requireAny("student.view", "placement.grade"))
                        .requestMatchers("/api/admin/**").denyAll()
                        .requestMatchers("/api/teaching/**").access(guard.requireAny("class.teach", "class.manage"))
                        // Khu Học viên (learn.access) kiểm bằng @LearnerApi trong LearnerApiInterceptor
                        // webhook xác thực bằng chữ ký của cổng thanh toán, không bằng token
                        .requestMatchers(HttpMethod.POST, "/api/payments/webhook/*").permitAll()
                        .requestMatchers("/actuator/health/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(publicPostsIgnoreBearer())
                        .jwt(j -> j.decoder(new ActiveUserJwtDecoder(decoder, jdbc))) // khóa tài khoản có hiệu lực ngay
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .build();
    }
}
