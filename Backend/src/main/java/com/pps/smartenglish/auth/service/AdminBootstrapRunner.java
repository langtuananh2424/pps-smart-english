package com.pps.smartenglish.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Khởi động xong (Flyway đã chạy) thì đảm bảo có admin theo app.bootstrap-admin; để trống tên đăng nhập thì bỏ qua. */
@Component
class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapService bootstrap;
    private final String username;
    private final String email;
    private final String password;
    private final String displayName;

    AdminBootstrapRunner(AdminBootstrapService bootstrap,
                         @Value("${app.bootstrap-admin.username:}") String username,
                         @Value("${app.bootstrap-admin.email:}") String email,
                         @Value("${app.bootstrap-admin.password:}") String password,
                         @Value("${app.bootstrap-admin.display-name:}") String displayName) {
        this.bootstrap = bootstrap;
        this.username = username;
        this.email = email;
        this.password = password;
        this.displayName = displayName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank()) {
            if (!password.isEmpty() || !email.isBlank()) {
                // Cấu hình kiểu cũ (chỉ ADMIN_EMAIL) không được bỏ qua lặng lẽ: người vận hành tưởng đã có admin.
                throw new IllegalStateException("ADMIN_USERNAME is missing: the admin signs in with a username, ADMIN_EMAIL is optional");
            }
            log.debug("ADMIN_USERNAME not configured, skipping admin creation");
            return;
        }
        bootstrap.ensure(username, email, password, displayName);
    }
}
